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
}
