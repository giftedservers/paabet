package co.ke.paabet.android.data

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Query
import java.util.concurrent.TimeUnit

private const val BASE_URL = "https://www.paabet.co.ke/"

class SecureSessionStore(context: Context) {
    private val key = MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build()
    private val prefs = EncryptedSharedPreferences.create(context, "paabet_session", key,
        EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
        EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM)
    fun load(): String? = prefs.getString("cookie", null)
    fun save(value: String?) { prefs.edit().apply { if (value == null) remove("cookie") else putString("cookie", value) }.apply() }
}
class SessionCookieJar(private val store: SecureSessionStore) : CookieJar {
    override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) { cookies.firstOrNull { it.name == "PHPSESSID" }?.let { store.save(it.toString()) } }
    override fun loadForRequest(url: HttpUrl): List<Cookie> = store.load()?.let { Cookie.parse(url, it) }?.let(::listOf) ?: emptyList()
}
data class UserDto(val id: Long? = null, val name: String? = null, val email: String? = null, val phone: String? = null, val balance: Long? = null)
data class RoundDto(val id: Long? = null, val status: String? = null, val multiplier: Double? = null, val started_at_ms: Long? = null)
data class BetDto(val id: Long? = null, val round_id: Long? = null, val amount: Long? = null, val status: String? = null, val payout: Long? = null, val slot: Int? = null)
data class GameStateDto(val round: RoundDto? = null, val history: List<Any>? = null, val bets: List<BetDto>? = null)
data class ApiResponse(val ok: Boolean = false, val csrf: String? = null, val message: String? = null, val user: UserDto? = null, val balance: Long? = null, val state: GameStateDto? = null, val round: RoundDto? = null, val bets: List<BetDto>? = null, val id: Long? = null, val status: String? = null)
data class LoginRequest(val identifier: String, val password: String)
data class RegisterRequest(val name: String, val email: String, val phone: String, val password: String)
data class AmountRequest(val amount: Int)
data class BetRequest(val slot: Int, val amount: Int, val auto_cashout_cents: Int? = null)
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
    @POST("api/logout") suspend fun logout(@Body body: Map<String, String> = emptyMap()): ApiResponse
    @POST("api/bet") suspend fun placeBet(@Body body: BetRequest): ApiResponse
    @POST("api/deposit") suspend fun deposit(@Body body: AmountRequest): ApiResponse
    @POST("api/withdraw") suspend fun withdraw(@Body body: AmountRequest): ApiResponse
}
class CsrfInterceptor : okhttp3.Interceptor {
    @Volatile var token: String? = null
    override fun intercept(chain: okhttp3.Interceptor.Chain): okhttp3.Response {
        val req = chain.request().newBuilder().apply {
            if (original.method != "GET") token?.let { header("X-CSRF-TOKEN", it) }
            header("Accept", "application/json")
            header("X-Requested-With", "XMLHttpRequest")
        }.build()
        return chain.proceed(req)
    }
}
data class ApiClient(val api: PaabetApi, val csrf: CsrfInterceptor)
object ApiFactory {
    fun create(context: Context): ApiClient {
        val csrf = CsrfInterceptor()
        val client = OkHttpClient.Builder().cookieJar(SessionCookieJar(SecureSessionStore(context)))
            .addInterceptor(csrf).connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
        val api = Retrofit.Builder().baseUrl(BASE_URL).client(client).addConverterFactory(GsonConverterFactory.create()).build().create(PaabetApi::class.java)
        return ApiClient(api, csrf)
    }
}
