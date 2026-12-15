# MealBook keeps no reflection-based code. kotlinx.serialization's @Serializable classes are
# always used through their generated serializer() (never looked up by name), and the library
# ships its own R8 rules for that, so we add none.

# Credential Manager loads its Play services provider by name (from its own docs).
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** {
  *;
}
