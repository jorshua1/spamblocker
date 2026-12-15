# Keep Android manifest components intact under R8
-keep class com.example.spamblocker.MainActivity { *; }
-keep class com.example.spamblocker.SpamCallScreeningService { *; }
-keep class com.example.spamblocker.ConfigReceiver { *; }
-keep class com.example.spamblocker.NotificationActionReceiver { *; }
