# MealBook keeps no reflection-based code: kotlinx.serialization is used only through
# JsonElement trees, so it needs no keep rules.

# Credential Manager loads its Play services provider by name (from its own docs).
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** {
  *;
}
