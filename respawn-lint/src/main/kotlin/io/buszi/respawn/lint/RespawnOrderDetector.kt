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
import com.intellij.psi.PsiMethod
import com.intellij.psi.PsiRecursiveElementWalkingVisitor
import org.jetbrains.kotlin.psi.KtAnonymousInitializer
import org.jetbrains.kotlin.psi.KtCallExpression
import org.jetbrains.kotlin.psi.KtCallableReferenceExpression
import org.jetbrains.kotlin.psi.KtClassOrObject
import org.jetbrains.kotlin.psi.KtDotQualifiedExpression
import org.jetbrains.kotlin.psi.KtExpression
import org.jetbrains.kotlin.psi.KtFile
import org.jetbrains.kotlin.psi.KtLambdaArgument
import org.jetbrains.kotlin.psi.KtLambdaExpression
import org.jetbrains.kotlin.psi.KtLiteralStringTemplateEntry
import org.jetbrains.kotlin.psi.KtNamedFunction
import org.jetbrains.kotlin.psi.KtPrimaryConstructor
import org.jetbrains.kotlin.psi.KtProperty
import org.jetbrains.kotlin.psi.KtSecondaryConstructor
import org.jetbrains.kotlin.psi.KtStringTemplateExpression
import org.jetbrains.uast.UCallExpression
import org.jetbrains.uast.UElement
import org.jetbrains.uast.UReferenceExpression
import org.jetbrains.uast.USimpleNameReferenceExpression
import org.jetbrains.uast.getContainingUClass
import org.jetbrains.uast.getContainingUFile

/**
 * A detector that checks whether `onInit`, `onRestore`, or `isRestored` are invoked 
 * before `respawnMutableStateFlow` has been initialized in the class.
 */
class RespawnOrderDetector : Detector(), SourceCodeScanner {

    override fun getApplicableUastTypes(): List<Class<out UElement>> = listOf(
        UCallExpression::class.java,
        USimpleNameReferenceExpression::class.java
    )

    override fun createUastHandler(context: JavaContext): UElementHandler {
        return object : UElementHandler() {
            override fun visitCallExpression(node: UCallExpression) {
                val methodName = node.methodName ?: return
                if (methodName != "onInit" && methodName != "onRestore" && methodName != "isRestored") return
                if (!isRespawnElement(context, node)) return

                val targetKey = extractCallKey(node)
                checkOrder(context, node, methodName, targetKey)
            }

            override fun visitSimpleNameReferenceExpression(node: USimpleNameReferenceExpression) {
                if (node.identifier != "isRestored") return
                if (node.uastParent is UCallExpression) return
                if (!isRespawnElement(context, node)) return

                checkOrder(context, node, "isRestored", DEFAULT_KEY_SENTINEL)
            }
        }
    }

    private fun checkOrder(
        context: JavaContext,
        element: UElement,
        checkMethodName: String,
        targetKey: String
    ) {
        val containingClass = element.getContainingUClass() ?: return
        val classPsi = containingClass.sourcePsi ?: return

        val flowOffset = findFlowOffset(classPsi, targetKey)
        val isDefaultKey = isDefaultStateKey(targetKey)
        val keyDisplay = if (isDefaultKey) "the default state" else "key '$targetKey'"

        if (flowOffset == null) {
            context.report(
                issue = ISSUE_CALL_ORDER,
                location = context.getLocation(element),
                message = "`$checkMethodName` was called for $keyDisplay, but `respawnMutableStateFlow` is never initialized in this class."
            )
        } else {
            val checkPsi = element.sourcePsi
            val checkOffset = checkPsi?.textRange?.startOffset ?: (checkPsi?.textOffset ?: 0)
            val inInitializer = isInsideInitializer(checkPsi, classPsi)

            if (inInitializer && checkOffset < flowOffset) {
                context.report(
                    issue = ISSUE_CALL_ORDER,
                    location = context.getLocation(element),
                    message = "`$checkMethodName` must be called after `respawnMutableStateFlow` is initialized for $keyDisplay. In Kotlin, initializers execute in top-to-bottom order."
                )
            }
        }
    }

    private fun isInsideInitializer(element: PsiElement?, classPsi: PsiElement): Boolean {
        var current = element
        while (current != null && current !== classPsi) {
            if (current is KtAnonymousInitializer) {
                return true
            }
            if (current is KtProperty) {
                val initializer = current.initializer
                if (initializer != null && element != null && initializer.textRange.contains(element.textRange)) {
                    return true
                }
            }
            if (current is KtPrimaryConstructor) {
                return true
            }
            if (current is KtNamedFunction || current is KtSecondaryConstructor) {
                return false
            }
            current = current.parent
        }
        return true
    }

    private fun findFlowOffset(classPsi: PsiElement, targetKey: String): Int? {
        var minOffset: Int? = null

        classPsi.accept(object : PsiRecursiveElementWalkingVisitor() {
            override fun visitElement(el: PsiElement) {
                if (el is KtClassOrObject && el !== classPsi) {
                    return // Do not descend into nested classes/objects
                }

                if (el is KtCallExpression) {
                    val callee = el.calleeExpression?.text
                    if (callee == "respawnMutableStateFlow") {
                        val key = extractKeyFromKtCall(el)
                        if (keysMatch(key, targetKey)) {
                            val offset = el.textRange.startOffset
                            if (minOffset == null || offset < minOffset!!) {
                                minOffset = offset
                            }
                        }
                    }
                }
                super.visitElement(el)
            }
        })

        return minOffset
    }

    private fun isDefaultStateKey(key: String): Boolean {
        return key == DEFAULT_KEY_SENTINEL || key == "respawn_state" || key == "RespawnDefaults.DEFAULT_KEY"
    }

    private fun keysMatch(key1: String, key2: String): Boolean {
        if (isDefaultStateKey(key1)) {
            return isDefaultStateKey(key2)
        }
        return key1 == key2
    }

    private fun isRespawnElement(context: JavaContext, element: UElement): Boolean {
        val resolved = when (element) {
            is UCallExpression -> element.resolve()
            is UReferenceExpression -> element.resolve()
            else -> null
        }

        if (resolved is PsiMethod) {
            val pkg = context.evaluator.getPackage(resolved)?.qualifiedName
            if (pkg != null && (pkg == "io.buszi.respawn" || pkg.startsWith("io.buszi.respawn."))) {
                return true
            }
            val cls = resolved.containingClass?.qualifiedName
            if (cls != null && cls.startsWith("io.buszi.respawn")) {
                return true
            }
            val ktFile = resolved.containingFile as? KtFile
            if (ktFile?.packageFqName?.asString() == "io.buszi.respawn") {
                return true
            }
            return false
        }

        if (element is UCallExpression) {
            val receiverType = element.receiverType?.canonicalText
            if (receiverType != null && receiverType.endsWith("SavedStateHandle")) {
                return true
            }
        }

        val file = element.getContainingUFile()
        return file?.imports?.any {
            it.importReference?.asSourceString()?.startsWith("io.buszi.respawn") == true
        } == true
    }

    private fun extractCallKey(node: UCallExpression): String {
        val ktCall = findKtCallExpression(node.sourcePsi)
        if (ktCall != null) {
            return extractKeyFromKtCall(ktCall)
        }
        return DEFAULT_KEY_SENTINEL
    }

    private fun findKtCallExpression(psi: PsiElement?): KtCallExpression? {
        if (psi == null) return null
        if (psi is KtCallExpression) return psi
        if (psi is KtDotQualifiedExpression) {
            val selector = psi.selectorExpression
            if (selector is KtCallExpression) return selector
        }
        for (child in psi.children) {
            val call = findKtCallExpression(child)
            if (call != null) return call
        }
        return null
    }

    private fun extractKeyFromKtCall(call: KtCallExpression): String {
        for (arg in call.valueArguments) {
            if (arg.isNamed() && arg.getArgumentName()?.asName?.asString() == "key") {
                val expr = arg.getArgumentExpression()
                return extractKeyString(expr)
            }
        }

        val calleeName = call.calleeExpression?.text
        val positionalArgs = call.valueArguments.filter { !it.isNamed() && it !is KtLambdaArgument }

        if (calleeName == "respawnMutableStateFlow") {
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
        } else if (calleeName == "onInit" || calleeName == "onRestore" || calleeName == "isRestored") {
            if (positionalArgs.isNotEmpty()) {
                val firstExpr = positionalArgs[0].getArgumentExpression()
                if (firstExpr !is KtLambdaExpression) {
                    return extractKeyString(firstExpr)
                }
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
        val text = expr.text.trim().trim('"', '\'')
        return text
    }

    companion object {
        private const val DEFAULT_KEY_SENTINEL = "__RESPAWN_DEFAULT_KEY__"

        val ISSUE_CALL_ORDER: Issue = Issue.create(
            id = "RespawnCallOrder",
            briefDescription = "Respawn lifecycle callback or status check called before state flow initialization",
            explanation = """
                `onInit`, `onRestore`, and `isRestored` rely on the restoration flag recorded by `respawnMutableStateFlow`.
                
                If called before `respawnMutableStateFlow` is initialized (or if `respawnMutableStateFlow` is never called), 
                `isRestored` will default to `false` and `onInit` will falsely execute on process death.
                
                Ensure `respawnMutableStateFlow` is declared before any lifecycle callbacks or `init` blocks.
            """.trimIndent(),
            category = Category.CORRECTNESS,
            priority = 8,
            severity = Severity.ERROR,
            implementation = Implementation(
                RespawnOrderDetector::class.java,
                Scope.JAVA_FILE_SCOPE
            )
        )
    }
}
