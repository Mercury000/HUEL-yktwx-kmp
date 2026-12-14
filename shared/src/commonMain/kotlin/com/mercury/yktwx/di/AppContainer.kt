package com.mercury.yktwx.di

import androidx.datastore.core.DataStoreFactory
import androidx.datastore.core.okio.OkioStorage
import androidx.lifecycle.SavedStateHandle
import com.mercury.yktwx.*
import com.mercury.yktwx.analytics.AnalyticsBackend
import com.mercury.yktwx.analytics.AppAnalytics
import com.mercury.yktwx.analytics.NoOpAnalyticsBackend
import com.mercury.yktwx.data.*
import com.mercury.yktwx.data.life.*
import com.mercury.yktwx.platform.AppConfig
import com.mercury.yktwx.platform.PlatformContext
import com.mercury.yktwx.platform.createAppHttpClients
import com.mercury.yktwx.platform.createAppDirectories
import com.mercury.yktwx.ui.ThemeSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.SupervisorJob
import okio.FileSystem

class AppContainer(
    val context: PlatformContext,
    analyticsBackend: AnalyticsBackend = NoOpAnalyticsBackend,
    private val alipayInstalled: () -> Boolean = { false },
    private val clientIp: () -> String = { "" },
) {
    val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val preferencesScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val httpClients = createAppHttpClients()
    val analytics = AppAnalytics(analyticsBackend)
    internal val networkMonitor: NetworkMonitor = createNetworkMonitor(context)
    private val dirs = createAppDirectories(context)

    internal val dataStore = DataStoreFactory.create(
        storage = OkioStorage(
            fileSystem = dirs.fileSystem,
            serializer = AppPreferencesSerializer,
            producePath = { dirs.filesDir.resolve("datastore").resolve("app-preferences.json") },
        ),
        scope = preferencesScope,
    )

    private val updateClients = createUpdateClients(context, httpClients.update)
    internal val updateCheckClient: UpdateCheckClient = updateClients.first
    val updateInstallerClient: UpdateInstallerClient = updateClients.second

    internal val preferencesRepository = AppPreferencesRepository(
        dataStore,
        applicationScope,
        verifyManifest = { body, channel ->
            updateCheckClient.verifyCached(body, channel) ?: error("Manifest verification unavailable")
        },
    )
    val themeSettings = ThemeSettings(preferencesRepository)

    internal val updateCheckStore = UpdateCheckStore(
        preferencesRepository,
        verifyCached = { body, channel ->
            updateCheckClient.verifyCached(body, channel)?.first ?: error("Manifest verification unavailable")
        },
    )

    val vault: Vault = SecureVault(context)
    val displayCache = DisplayCache(context)
    internal val avatarStore = LocalAvatarStore(context)
    val avatarDecoder = AvatarDecoder(context)
    val lifeStore: LifeDeviceStore = LifeDeviceAccountStore(context)
    val huiStore: Hui798Store = Hui798AccountStore(context)
    val hellobikeStore: HellobikeStore = HellobikeAccountStore(context)

    val yktService: YktService = YktApi(httpClients.service)
    val rechargeService: RechargeService = RechargeApi(httpClients.service)
    val feeService: FeeService = FeeApi(httpClients.service)
    val cardService: CardService = CardServiceApi(httpClients.service)
    val profileService: ProfileService = ProfileApi(httpClients.service, httpClients.publicRead)
    val lifeDeviceApi = LifeDeviceApi(AppConfig.PANGGUI_API_SECRET, httpClients.service)
    val hui798Service: Hui798Service = Hui798Api(AppConfig.HUI798_API_GATEWAY, AppConfig.HUI798_SIGN_SALT, httpClients.service)
    internal val hellobikeIdentity = HellobikeClientIdentity(context)
    val hellobikeService: HellobikeService = HellobikeApi(
        client = httpClients.service,
        userAgent = hellobikeIdentity::userAgent,
        ssid = hellobikeIdentity::ssid,
        alipayInstalled = alipayInstalled,
        clientIp = clientIp,
    )
    val hellobikeLocationService: HellobikeLocationService = createHellobikeLocationService(context)

    internal val overviewReads = SharedReadStore(applicationScope)
    internal val cardReads = SharedReadStore(applicationScope)
    internal val accountDataChanges = AccountDataChanges()

    val accountRepository = AccountRepository(
        service = yktService,
        vault = vault,
        rechargeService = rechargeService,
        feeService = feeService,
        cardService = cardService,
        profileService = profileService,
        displayCache = displayCache,
        overviewReads = overviewReads,
        cardReads = cardReads,
        dataChanges = accountDataChanges,
    )

    internal fun createAppNavigationViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        AppNavigationViewModel(savedState)
    internal fun createPaymentViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        PaymentViewModel(accountRepository, analytics, savedState)
    internal fun createHallViewModel() = HallViewModel(accountRepository, preferencesRepository)
    internal fun createMyViewModel() = MyViewModel(accountRepository)
    internal fun createBillViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        BillViewModel(accountRepository, analytics, savedState)
    internal fun createRechargeViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        RechargeViewModel(accountRepository, analytics, savedState)
    internal fun createFeeViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        FeeViewModel(accountRepository, analytics, savedState)
    internal fun createCardServiceViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        CardServiceViewModel(accountRepository, savedState)
    internal fun createCardPasswordViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        CardPasswordViewModel(accountRepository, savedState)
    internal fun createAvatarViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        AvatarViewModel(avatarStore, avatarDecoder, savedState)
    internal fun createLifeDevicesViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        LifeDevicesViewModel(lifeDeviceApi, lifeStore, analytics, savedState)
    internal fun createHui798ViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        Hui798ViewModel(hui798Service, huiStore, analytics, savedState)
    internal fun createHellobikeViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        HellobikeViewModel(hellobikeService, hellobikeStore, hellobikeLocationService, analytics, savedState)
    internal fun createAppUpdateViewModel(savedState: SavedStateHandle = SavedStateHandle()) =
        AppUpdateViewModel(updateCheckStore, updateCheckClient, updateInstallerClient, analytics, savedState)
}
