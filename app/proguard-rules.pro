# M0 暂无需 keep 规则。后续按需补：
# - 反射/序列化模型（DataModel / pb schema）
# - JNI（本工程无 native）

# androidx.security:security-crypto 依赖的 Tink 引用了 errorprone 注解，
# 这些是**编译期注解**、运行时不存在，R8 只报缺失类，无需打包进来。
# 规则来源：app/build/outputs/mapping/release/missing_rules.txt（AGP 自动生成）
-dontwarn com.google.errorprone.annotations.CanIgnoreReturnValue
-dontwarn com.google.errorprone.annotations.CheckReturnValue
-dontwarn com.google.errorprone.annotations.Immutable
-dontwarn com.google.errorprone.annotations.RestrictedApi
