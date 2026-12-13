# These entry points run in separate app_process instances.
-keep class com.hilight.core.RevealHelper { public static void main(java.lang.String[]); }
-keep class com.hilight.studio.HiLightUserService { public <init>(); public *; }
