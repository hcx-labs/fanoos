package app.fanoos

import android.app.Application
import android.content.Context
import app.fanoos.data.Api
import app.fanoos.data.AppDataStore
import app.fanoos.data.DevicePrefs
import app.fanoos.data.FanoosHeaders
import app.fanoos.data.PersistentCookieJar
import app.fanoos.data.Server
import app.fanoos.data.SessionRepository
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.Cache
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/** Everything the app shares, built once. */
class AppContainer(context: Context) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val prefs = context.getSharedPreferences("fanoos", Context.MODE_PRIVATE)
    val server = Server(prefs)
    val cookies = PersistentCookieJar(context.getSharedPreferences("fanoos.cookies", Context.MODE_PRIVATE))
    val devicePrefs = DevicePrefs(prefs)

    /** One client for the API, images and media: they all need the session cookie. */
    val http: OkHttpClient = OkHttpClient.Builder()
        .cookieJar(cookies)
        .addInterceptor(FanoosHeaders(server, "Fanoos-Android/${BuildConfig.VERSION_NAME}"))
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .cache(Cache(context.cacheDir.resolve("http"), 32L * 1024 * 1024))
        // Images, API calls and media all go to one host (the server): allow more than OkHttp's 5 at once.
        .dispatcher(Dispatcher().apply { maxRequests = 64; maxRequestsPerHost = 24 })
        .build()

    val api = Api(http, server)
    val appData = AppDataStore(api, scope)
    val session = SessionRepository(api, server, cookies, appData)
}

class FanoosApp : Application(), SingletonImageLoader.Factory {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(context)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { container.http })) }
            .memoryCache { MemoryCache.Builder().maxSizePercent(context, 0.25).build() }
            .diskCache { DiskCache.Builder().directory(context.cacheDir.resolve("images")).maxSizeBytes(256L * 1024 * 1024).build() }
            .crossfade(true)
            .build()
}

val Context.container: AppContainer get() = (applicationContext as FanoosApp).container
