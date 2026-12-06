# Android account and FCM setup

The Android client reads these build-time values from Gradle properties (`-PKEY=value`) or matching environment variables:

- `HARMONIX_API_URL`
- `SUPABASE_URL`
- `SUPABASE_ANON_KEY`
- `FCM_APPLICATION_ID`
- `FCM_API_KEY`
- `FCM_PROJECT_ID`
- `FCM_SENDER_ID`

The Supabase URL and anon key are public client configuration. Never put the service-role key, FCM service-account JSON, or Brevo key in the Android app.

Add `harmonix://auth/callback` to Supabase Auth's allowed redirect URLs and configure Google as a Supabase OAuth provider. Android exchanges the PKCE authorization code itself; it does not use Google Identity or Firebase Auth.

FCM remains optional until the Android client values for the existing Firebase project are supplied. The app initializes Firebase Messaging only when all four FCM fields are present. No `google-services.json` is generated or checked in by this change. Without those values, email/password account features build normally and desktop approval notifications stay disabled.
