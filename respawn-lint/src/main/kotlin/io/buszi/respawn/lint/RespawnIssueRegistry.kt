package io.buszi.respawn.lint

import com.android.tools.lint.client.api.IssueRegistry
import com.android.tools.lint.client.api.Vendor
import com.android.tools.lint.detector.api.CURRENT_API
import com.android.tools.lint.detector.api.Issue

class RespawnIssueRegistry : IssueRegistry() {
    override val issues: List<Issue> = listOf(
        RespawnOrderDetector.ISSUE_CALL_ORDER,
        RespawnDuplicateKeyDetector.ISSUE_DUPLICATE_KEY,
    )

    override val api: Int = CURRENT_API
    override val minApi: Int = 14

    override val vendor: Vendor = Vendor(
        vendorName = "Respawn",
        feedbackUrl = "https://github.com/buszi/Respawn/issues",
        contact = "https://github.com/buszi/Respawn"
    )
}
