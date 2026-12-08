# communis R8 rules (release only).

# Strip all android.util.Log calls from release builds: no user content in logs (CLAUDE.md §5).
-assumenosideeffects class android.util.Log {
    public static boolean isLoggable(java.lang.String, int);
    public static int v(...);
    public static int d(...);
    public static int i(...);
    public static int w(...);
    public static int e(...);
    public static int wtf(...);
    public static int println(...);
    public static java.lang.String getStackTraceString(java.lang.Throwable);
}

# Don't keep source file names/line numbers in release builds.
-renamesourcefileattribute SourceFile
