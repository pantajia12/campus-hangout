package com.campushangout.android.di

import android.content.Context
import com.campushangout.android.BuildConfig
import com.campushangout.android.core.network.NetworkFactory
import com.campushangout.android.core.network.ServerConfig
import com.campushangout.android.core.session.SessionManager
import com.campushangout.android.core.session.SessionStore
import com.campushangout.android.core.session.TokenHolder
import com.campushangout.android.data.auth.AuthApi
import com.campushangout.android.data.auth.AuthRepository
import com.campushangout.android.data.block.BlockApi
import com.campushangout.android.data.block.BlockRepository
import com.campushangout.android.data.chat.ChatApi
import com.campushangout.android.data.chat.ChatRepository
import com.campushangout.android.data.chat.ChatSocket
import com.campushangout.android.data.friend.FriendApi
import com.campushangout.android.data.friend.FriendRepository
import com.campushangout.android.data.push.DeviceApi
import com.campushangout.android.data.push.PushManager
import com.campushangout.android.data.report.ReportApi
import com.campushangout.android.data.report.ReportRepository
import com.campushangout.android.data.room.RoomApi
import com.campushangout.android.data.room.RoomRepository
import com.campushangout.android.core.image.ProfileImages
import com.campushangout.android.push.DeepLinks
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import retrofit2.Retrofit

/**
 * Creates the app's long-lived objects once (manual dependency injection).
 * Screens get them through [com.campushangout.android.ui.LocalAppContainer].
 *
 * Every property has an explicit type: the 401 callback below refers to [sessionManager],
 * which is declared later, and inferred types would make that a recursive type check.
 */
class AppContainer(context: Context) {

    private val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val serverConfig: ServerConfig = ServerConfig(BuildConfig.API_BASE_URL, switchable = BuildConfig.SERVER_SWITCH)
    private val tokenHolder: TokenHolder = TokenHolder()
    private val sessionStore: SessionStore = SessionStore(context.applicationContext)

    private val okHttpClient: OkHttpClient = NetworkFactory.okHttpClient(
        serverConfig = serverConfig,
        tokenProvider = { tokenHolder.token },
        onUnauthorized = { sessionManager.onUnauthorized() },
    )
    private val retrofit: Retrofit = NetworkFactory.retrofit(okHttpClient)

    val authRepository: AuthRepository = AuthRepository(
        api = retrofit.create(AuthApi::class.java),
        json = NetworkFactory.json,
        contentResolver = context.applicationContext.contentResolver,
    )
    val roomRepository: RoomRepository = RoomRepository(
        api = retrofit.create(RoomApi::class.java),
        json = NetworkFactory.json,
    )
    val chatRepository: ChatRepository = ChatRepository(
        api = retrofit.create(ChatApi::class.java),
        json = NetworkFactory.json,
        scope = appScope,
    )
    val friendRepository: FriendRepository = FriendRepository(
        api = retrofit.create(FriendApi::class.java),
        json = NetworkFactory.json,
    )
    val reportRepository: ReportRepository = ReportRepository(
        api = retrofit.create(ReportApi::class.java),
        json = NetworkFactory.json,
    )
    val blockRepository: BlockRepository = BlockRepository(
        api = retrofit.create(BlockApi::class.java),
        json = NetworkFactory.json,
    )

    /** Profile photos, loaded with the same client (server address and token) and kept in memory. */
    val profileImages: ProfileImages = ProfileImages(okHttpClient)

    /** Push notifications (only active in builds made with google-services.json). */
    val pushManager: PushManager = PushManager(
        context = context.applicationContext,
        api = retrofit.create(DeviceApi::class.java),
        json = NetworkFactory.json,
        scope = appScope,
        isSignedIn = { tokenHolder.token != null },
    )

    /** Where a tapped notification wants to go. */
    val deepLinks: DeepLinks = DeepLinks()

    /** Live events (new messages, room changes). Connected only while an approved user has the app open. */
    val chatSocket: ChatSocket = ChatSocket(
        client = okHttpClient,
        json = NetworkFactory.json,
        scope = appScope,
    )

    val sessionManager: SessionManager = SessionManager(
        store = sessionStore,
        serverConfig = serverConfig,
        tokenHolder = tokenHolder,
        authRepository = authRepository,
        pushManager = pushManager,
        scope = appScope,
    )
}
