# R8 rules for release builds. The engine (youtubedl-android 0.18.1) ships no consumer rules.
# Open-source app: keep real names so stack traces in the owner's diagnostic log stay readable.
-dontobfuscate
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# Engine and ffmpeg wrappers, including the JSON mapper classes.
-keep class com.yausername.** { *; }
# ZipUtils.unzip: commons-compress creates zip extra-field classes reflectively (docs/RESEARCH-LOG.md).
-keep class org.apache.commons.compress.archivers.zip.** { *; }
# Jackson databind is reflection driven.
-keep class com.fasterxml.jackson.** { *; }

# Jackson's optional desktop-Java support; these classes do not exist on Android.
-dontwarn java.beans.ConstructorProperties
-dontwarn java.beans.Transient
-dontwarn org.w3c.dom.bootstrap.DOMImplementationRegistry
