package com.campushangout.server.common.legal

/**
 * Versions of the documents users agree to at sign-up. The texts are in resources/static/legal
 * (served at /legal/...) and in the app. Change the version together with the text, so the stored
 * consent says which text someone agreed to.
 */
object LegalDocuments {
    const val TERMS_VERSION = "2026-12-06"
    const val PRIVACY_VERSION = "2026-12-06"
}
