package io.buszi.respawn.lint

import com.android.tools.lint.client.api.UElementHandler
import com.android.tools.lint.detector.api.Category
import com.android.tools.lint.detector.api.Detector
import com.android.tools.lint.detector.api.Implementation
import com.android.tools.lint.detector.api.Issue
import com.android.tools.lint.detector.api.JavaContext
import com.android.tools.lint.detector.api.Scope
import com.android.tools.lint.detector.api.Severity
import com.android.tools.lint.detector.api.SourceCodeScanner
import com.intellij.psi.PsiElement
import com.intellij.psi.PsiRecursiveElementWalkingVisitor
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableReferenceExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtLiteralStringTemplateEntry
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.uast.UClass
import org.jetbrains.uast.UElement

/**
 * A detector that checks whether multiple `respawnMutableStateFlow` calls
 * within the same class/scope reuse the same key (including the default key).
 */
class RespawnDuplicateKeyDetector : Detector(), SourceCodeScanner {

    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(
        UClass::class.java
    )

    override fun createUastHandler(context: JavaContext): UElementHandler {
        return object : UElementHandler() {
            override fun visitClass(node: UClass) {
                val classPsi = node.sourcePsi ?: return
                checkDuplicateKeys(context, classPsi)
            }
        }
    }

    private fun checkDuplicateKeys(context: JavaContext, classPsi: PsiElement) {
        val callsByKey = mutableMapOf<String, MutableList<KtCallExpression>>()

        classPsi.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(el: PsiElement) {
                if (el is KtClassOrObject && el !== classPsi) {
                    return // Do not descend into nested classes/objects; they are inspected separately
                }

                if (el is KtCallExpression) {
                    val callee = el.calleeExpression?.text
                    if (callee == "respawnMutableStateFlow") {
                        val key = extractKeyFromKtCall(el)
                        val normalizedKey = normalizeKey(key)
                        callsByKey.getOrPut(normalizedKey) { mutableListOf() }.add(el)
                    }
                }
                super.visitElement(el)
            }
        })

        for ((normalizedKey, calls) in callsByKey) {
            if (calls.size > 1) {
                val isDefault = normalizedKey == DEFAULT_KEY_SENTINEL
                val keyDisplay = if (isDefault) "the default state key" else "key '$normalizedKey'"

                // Report on all duplicate calls (from the 2nd one onward)
                for (i in 1 until calls.size) {
                    val duplicateCall = calls[i]
                    val firstCall = calls[0]

                    val location = context.getLocation(duplicateCall)
                    val firstLocation = context.getLocation(firstCall)
                    firstLocation.message = "First `respawnMutableStateFlow` declaration here"
                    location.secondary = firstLocation

                    context.report(
                        issue = ISSUE_DUPLICATE_KEY,
                        location = location,
                        message = "`respawnMutableStateFlow` called with $keyDisplay, which is already used by another flow in this class. Each state flow must have a unique key."
                    )
                }
            }
        }
    }

    private fun normalizeKey(key: String): String {
        if (key == DEFAULT_KEY_SENTINEL || key == "respawn_state" || key == "RespawnDefaults.DEFAULT_KEY") {
            return DEFAULT_KEY_SENTINEL
        }
        return key
    }

    private fun extractKeyFromKtCall(call: KtCallExpression): String {
        for (arg in call.valueArguments) {
            if (arg.isNamed() && arg.getArgumentName()?.asName?.asString() == "key") {
                val expr = arg.getArgumentExpression()
                return extractKeyString(expr)
            }
        }

        val positionalArgs = call.valueArguments.filter { !it.isNamed() && it !is KtLambdaArgument }

        if (positionalArgs.size >= 3) {
            val keyExpr = positionalArgs[2].getArgumentExpression()
            return extractKeyString(keyExpr)
        } else if (positionalArgs.size == 2) {
            val firstExpr = positionalArgs[0].getArgumentExpression()
            if (firstExpr is KtLambdaExpression || firstExpr is KtCallableReferenceExpression) {
                val keyExpr = positionalArgs[1].getArgumentExpression()
                return extractKeyString(keyExpr)
            }
        }

        return DEFAULT_KEY_SENTINEL
    }

    private fun extractKeyString(expr: KtExpression?): String {
        if (expr == null) return DEFAULT_KEY_SENTINEL
        if (expr is KtStringTemplateExpression) {
            val entries = expr.entries
            if (entries.isEmpty()) return ""
            if (entries.size == 1 && entries[0] is KtLiteralStringTemplateEntry) {
                return entries[0].text
            }
        }
        return expr.text.trim().trim('"', '\'')
    }

    companion object {
        private const val DEFAULT_KEY_SENTINEL = "__RESPAWN_DEFAULT_KEY__"

        val ISSUE_DUPLICATE_KEY: Issue = Issue.create(
            id = "RespawnDuplicateKey",
            briefDescription = "Duplicate key used for respawnMutableStateFlow",
            explanation = """
                Multiple `respawnMutableStateFlow` calls within the same class use the same key (or multiple flows use the default key without specifying unique keys).
                
                Each `respawnMutableStateFlow` registers a `SavedStateProvider` and restores its state using its key. Reusing keys causes state collisions and overwrites saved state.
                
                Specify a unique `key` parameter for each `respawnMutableStateFlow`.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 8,
            severity = Severity.ERROR,
            implementation = Implementation(
                RespawnDuplicateKeyDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }
}
