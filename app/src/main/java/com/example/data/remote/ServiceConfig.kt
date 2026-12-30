package com.example.data.remote

import com.example.BuildConfig

object ServiceConfig {
    val supabaseUrl: String
        get() = BuildConfig.SUPABASE_URL.trim().trimEnd('/')

    val supabaseAnonKey: String
        get() = BuildConfig.SUPABASE_ANON_KEY.trim()

    val googleWebClientId: String
        get() = BuildConfig.GOOGLE_WEB_CLIENT_ID.trim()

    val twilioVerifyEndpoint: String
        get() = BuildConfig.TWILIO_VERIFY_ENDPOINT.trim()

    val mailchimpSubscribeEndpoint: String
        get() = BuildConfig.MAILCHIMP_SUBSCRIBE_ENDPOINT.trim()

    val base44AppId: String
        get() = BuildConfig.BASE44_APP_ID.trim()

    const val base44ServerUrl: String = "https://app.base44.com"
    const val base44AgentName: String = "support_agent"

    val isSupabaseConfigured: Boolean
        get() = supabaseUrl.startsWith("https://") &&
            !supabaseUrl.contains("YOUR_SUPABASE_URL") &&
            !supabaseUrl.contains("PASTE_URL") &&
            supabaseAnonKey.isNotBlank() &&
            !supabaseAnonKey.contains("YOUR_SUPABASE_ANON_KEY") &&
            !supabaseAnonKey.contains("PASTE_KEY")

    val isGoogleSignInConfigured: Boolean
        get() = googleWebClientId.isNotBlank() &&
            !googleWebClientId.contains("YOUR_GOOGLE_WEB_CLIENT_ID")

    val isTwilioConfigured: Boolean
        get() = twilioVerifyEndpoint.startsWith("https://") &&
            !twilioVerifyEndpoint.contains("YOUR_SUPABASE_EDGE_FUNCTION")

    val isMailchimpConfigured: Boolean
        get() = mailchimpSubscribeEndpoint.startsWith("https://") &&
            !mailchimpSubscribeEndpoint.contains("YOUR_SUPABASE_EDGE_FUNCTION")

    val isBase44Configured: Boolean
        get() = isValidBase44AppId(base44AppId)

    fun isValidBase44AppId(raw: String): Boolean {
        val clean = raw.trim()
        return clean.isNotBlank() &&
            !clean.equals("PASTE_YOUR_APP_ID_HERE", ignoreCase = true) &&
            !clean.contains("YOUR_BASE44_APP_ID", ignoreCase = true) &&
            !clean.contains("PLACEHOLDER", ignoreCase = true)
    }
}
