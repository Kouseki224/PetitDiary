# 保留协程调试信息
-dontwarn kotlinx.coroutines.**

# ONNX Runtime 通过 JNI 绑定 native 方法，保留类与 native 方法名
-keep class ai.onnxruntime.** { *; }
-keepclasseswithmembernames class * { native <methods>; }
-dontwarn ai.onnxruntime.**

# 启动路径上的主题与主题控件保留原名，便于定位真机堆栈
-keep class io.github.kouseki224.petitdiary.ui.theme.** { *; }
-keep class io.github.kouseki224.petitdiary.ui.components.ThemeControlsKt { *; }
