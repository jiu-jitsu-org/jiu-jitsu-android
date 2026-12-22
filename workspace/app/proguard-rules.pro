# Kakao SDK JSON models (Kakao Android integration guide).
-keep class com.kakao.sdk.**.model.* { <fields>; }

# core:data uses KotlinJsonAdapterFactory without Moshi codegen, including annotated DTOs.
-keep @com.squareup.moshi.JsonClass class kr.bjj_oss.data.** { *; }

# Moshi Kotlin reflection fallback for DTOs without generated adapters.
-keep class kr.bjj_oss.data.model.dto.request.RefreshTokenRequest { *; }
-keep class kr.bjj_oss.data.model.dto.request.RegisterImageRequest { *; }
-keep class kr.bjj_oss.data.api.interceptor.TokenRefreshInterceptor$TokenErrorResponse { *; }

# Navigation resolves this enum argument using its serialized class name.
-keep enum kr.bjj_oss.setting.SettingDocument { *; }

# Runtime serializer lookup for Kotlin object destinations needs INSTANCE and serializer().
-keepclassmembers @kotlinx.serialization.Serializable class kr.bjj_oss.** {
    public static final *** INSTANCE;
    public kotlinx.serialization.KSerializer serializer();
}
