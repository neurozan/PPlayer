# Media3 creates the FFmpeg audio renderer by name (reflection), and FFmpeg calls back into it (JNI)
-keep class androidx.media3.decoder.ffmpeg.** { *; }

# Readable stack traces in crash reports
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
