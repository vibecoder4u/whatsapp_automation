# LeadKall does not package backend credentials or API access tokens.
# Keep SQLCipher classes used through the Room SupportOpenHelper integration.
-keep class net.zetetic.database.sqlcipher.** { *; }
-dontwarn net.zetetic.database.sqlcipher.**
