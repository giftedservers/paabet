package co.ke.paabet.android.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Interceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit
import java.io.IOException
import org.json.JSONObject

private const val BASE_URL = "https://www.paabet.co.ke/"
private const val PLAYER_COOKIE = "__Host-PaaPlayer"

class SecureSessionStore(context: Context) {
    private val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    private val prefs = EncryptedSharedPreferences.create(
        context, "paabet_session", key,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
    )
    fun load(): String? = prefs.getString("cookie", null)
    fun save(value: String?) {
        prefs.edit().apply {
            if (value == null) remove("cookie") else putString("cookie", value)
        }.apply()
    }
}

class SessionCookieJar(private val store: SecureSessionStore) : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
        cookies.firstOrNull { it.name == PLAYER_COOKIE }?.let { cookie ->
            store.save(if (cookie.expiresAt <= System.currentTimeMillis()) null else cookie.toString())
        }
    }
    override fun loadForRequest(url: HttpUrl): List<Cookie> {
        val raw = store.load() ?: return emptyList()
        val cookie = Cookie.parse(url, raw) ?: return emptyList()
        if (!cookie.matches(url) || cookie.expiresAt <= System.currentTimeMillis()) {
            store.save(null)
            return emptyList()
        }
        return listOf(cookie)
    }
}

data class UserDto(
    val id: Long? = null, val name: String? = null, val email: String? = null,
    val phone: String? = null, val balance: Long? = null,
    val phone_verified: Boolean = false, val turnover_required: Long = 0,
    val deposit_limit_kes: Int? = null, val excluded_until: Long? = null
)
data class RoundDto(
    val id: Long? = null, val status: String? = null,
    val starts_at_ms: Long? = null
)
data class HistoryDto(val id: Long? = null, val crash_cents: Long? = null)
data class BetDto(
    val id: Long? = null, val round_id: Long? = null, val amount: Long? = null,
    val status: String? = null, val payout: Long? = null, val slot: Int? = null,
    val cashout_cents: Long? = null, val auto_cashout_cents: Long? = null
)
data class MeGameDto(val balance: Long? = null, val bets: List<BetDto> = emptyList())
data class GameStateDto(
    val now_ms: Long? = null, val round: RoundDto? = null,
    val history: List<HistoryDto> = emptyList(), val bets: List<BetDto> = emptyList(),
    val me: MeGameDto? = null
)
data class LimitsDto(
    val deposit_min_kes: Int? = null, val deposit_max_kes: Int? = null,
    val deposit_24h_limit_kes: Int? = null, val deposit_24h_remaining_kes: Int? = null,
    val withdraw_min_kes: Int? = null, val withdraw_max_kes: Int? = null,
    val withdraw_24h_remaining_kes: Int? = null, val withdraw_available_kes: Int? = null
)
data class TransactionDto(
    val id: Long? = null, val kind: String? = null, val amount_kes: Long? = null,
    val status: String? = null, val receipt: String? = null, val created_at: Long? = null
)
data class ApiResponse(
    val ok: Boolean = false, val csrf: String? = null, val message: String? = null,
    val user: UserDto? = null, val balance: Long? = null,
    val now_ms: Long? = null, val round: RoundDto? = null,
    val history: List<HistoryDto> = emptyList(), val bets: List<BetDto>? = null,
    val me: MeGameDto? = null, val transactions: List<TransactionDto> = emptyList(),
    val limits: LimitsDto? = null, val id: Long? = null, val status: String? = null,
    val otp_required: Boolean = false, val phone: String? = null,
    val payout: Long? = null, val cashout_cents: Long? = null,
    val growth_rate: Double? = null, val max_multiplier: Double? = null,
    val min_bet: Int? = null, val max_bet: Int? = null,
    val min_deposit: Int? = null, val max_deposit: Int? = null,
    val min_withdraw: Int? = null, val max_withdraw: Int? = null,
    val deposits_enabled: Boolean = false, val withdrawals_enabled: Boolean = false,
    val mpesa_mode: String? = null
)
data class LoginRequest(val identifier: String, val password: String)
data class RegisterRequest(val phone: String, val email: String, val password: String, val age: Boolean = true)
data class OtpRequest(val sms_code: String)
data class AmountRequest(val amount: Int)
data class BetRequest(val slot: Int, val amount: Int, val auto: Double? = null)
data class RoundActionRequest(val round_id: Long, val slot: Int)
data class LimitsRequest(val deposit_limit_kes: Int)
data class ExcludeRequest(val days: Int)

interface PaabetApi {
    @GET("api/config") suspend fun config(): ApiResponse
    @GET("api/me") suspend fun me(): ApiResponse
    @GET("api/state") suspend fun state(): ApiResponse
    @GET("api/wallet") suspend fun wallet(): ApiResponse
    @GET("api/bets") suspend fun bets(): ApiResponse
    @GET("api/fair") suspend fun fair(): ApiResponse
    @GET("api/deposit/status") suspend fun depositStatus(@Query("id") id: Long): ApiResponse
    @POST("api/login") suspend fun login(@Body body: LoginRequest): ApiResponse
    @POST("api/register") suspend fun register(@Body body: RegisterRequest): ApiResponse
    @POST("api/login/otp/verify") suspend fun verifyLoginOtp(@Body body: OtpRequest): ApiResponse
    @POST("api/login/otp/resend") suspend fun resendLoginOtp(@Body body: Map<String, String> = emptyMap()): ApiResponse
    @POST("api/logout") suspend fun logout(@Body body: Map<String, String> = emptyMap()): ApiResponse
    @POST("api/bet") suspend fun placeBet(@Body body: BetRequest): ApiResponse
    @POST("api/cancel") suspend fun cancelBet(@Body body: RoundActionRequest): ApiResponse
    @POST("api/cashout") suspend fun cashout(@Body body: RoundActionRequest): ApiResponse
    @POST("api/deposit") suspend fun deposit(@Body body: AmountRequest): ApiResponse
    @POST("api/withdraw") suspend fun withdraw(@Body body: AmountRequest): ApiResponse
    @POST("api/limits") suspend fun setLimits(@Body body: LimitsRequest): ApiResponse
    @POST("api/self-exclude") suspend fun selfExclude(@Body body: ExcludeRequest): ApiResponse
}

class CsrfInterceptor : Interceptor {
    @Volatile var token: String? = null
    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val original = chain.request()
        val builder = original.newBuilder()
            .header("Accept", "application/json")
            .header("X-Requested-With", "XMLHttpRequest")
        if (original.method != "GET") token?.let { builder.header("X-CSRF-Token", it) }
        return chain.proceed(builder.build())
    }
}

class ApiErrorInterceptor : Interceptor {
    override fun intercept(chain: Interceptor.Chain): okhttp3.Response {
        val response = chain.proceed(chain.request())
        if (response.isSuccessful) return response
        val payload = response.peekBody(64 * 1024).string()
        val message = runCatching {
            JSONObject(payload).optJSONObject("error")?.optString("message")
        }.getOrNull()?.takeIf { !it.isNullOrBlank() }
            ?: "PAABET request failed (HTTP ${response.code})"
        response.close()
        throw IOException(message)
    }
}
data class ApiClient(val api: PaabetApi, val csrf: CsrfInterceptor)

object ApiFactory {
    fun create(context: Context): ApiClient {
        val csrf = CsrfInterceptor()
        val client = OkHttpClient.Builder()
            .cookieJar(SessionCookieJar(SecureSessionStore(context)))
            .addInterceptor(csrf)
            .addInterceptor(ApiErrorInterceptor())
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .writeTimeout(20, TimeUnit.SECONDS)
            .build()
        val api = Retrofit.Builder().baseUrl(BASE_URL).client(client)
            .addConverterFactory(GsonConverterFactory.create()).build()
            .create(PaabetApi::class.java)
        return ApiClient(api, csrf)
    }
}
