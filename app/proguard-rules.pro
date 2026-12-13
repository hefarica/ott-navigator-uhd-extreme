# R8 / resource-shrinking rules for the release build (base and full flavors).
#
# PLACEHOLDER: nothing is kept here yet. Compose, Media3, AndroidX and the TV libraries ship
# consumer ProGuard rules with their AARs, and AGP generates the keep rules for manifest
# components and for the app's own reachable code.
#
# Add a rule here only when a real keep requirement appears, for example:
#   - a JNI boundary (native modules calling back into Kotlin by name),
#   - reflection on class names,
#   - serialization / profile schema that R8 cannot see.
#
# Keep this file free of GMS/Play/Firebase/Cast/Billing suppressions: those artifacts are banned
# by the compatibility LAW and the build must never need rules for them.

# LuaJ ships a desktop-only JSR-223 provider. The app uses LuaC directly and
# excludes the service descriptor. Fail shrinking if the factory is retained.
-dontwarn javax.script.ScriptEngineFactory
-checkdiscard class org.luaj.vm2.script.LuaScriptEngineFactory
