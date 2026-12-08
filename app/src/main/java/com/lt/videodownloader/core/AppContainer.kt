package com.lt.videodownloader.core

import android.content.Context
import com.lt.videodownloader.data.local.AppDatabase
import com.lt.videodownloader.data.local.SettingsDataStore
import com.lt.videodownloader.data.repository.DownloadRepository
import com.lt.videodownloader.data.repository.SettingsRepository
import com.lt.videodownloader.data.repository.SharedLinkRepository
import com.lt.videodownloader.data.repository.VideoLibraryRepository
import com.lt.videodownloader.domain.share.SharedLinkProcessor
import com.lt.videodownloader.domain.share.SharedLinkReceiver
import com.lt.videodownloader.downloader.DownloadEngine
import com.lt.videodownloader.downloader.DownloadScheduler
import com.lt.videodownloader.source.AuthorizedWebsiteAdapter
import com.lt.videodownloader.source.DirectMediaAdapter
import com.lt.videodownloader.source.OfficialApiAdapter
import com.lt.videodownloader.source.UnsupportedSourceAdapter
import com.lt.videodownloader.source.VideoSourceRegistry

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val database: AppDatabase by lazy { AppDatabase.getInstance(appContext) }
    val settingsDataStore: SettingsDataStore by lazy { SettingsDataStore(appContext) }
    val storageHelper: StorageHelper by lazy { StorageHelper(appContext) }
    val notificationHelper: NotificationHelper by lazy { NotificationHelper(appContext) }
    val securityValidator: NetworkSecurityValidator by lazy { NetworkSecurityValidator() }
    val safeHttpExecutor: SafeHttpExecutor by lazy { SafeHttpExecutor(securityValidator) }

    val directMediaAdapter: DirectMediaAdapter by lazy { DirectMediaAdapter(safeHttpExecutor) }
    val officialApiAdapter: OfficialApiAdapter by lazy { OfficialApiAdapter(safeHttpExecutor, securityValidator) }
    val authorizedWebsiteAdapter: AuthorizedWebsiteAdapter by lazy {
        AuthorizedWebsiteAdapter(safeHttpExecutor, securityValidator, directMediaAdapter)
    }
    val unsupportedSourceAdapter: UnsupportedSourceAdapter by lazy { UnsupportedSourceAdapter() }

    val sourceRegistry: VideoSourceRegistry by lazy {
        VideoSourceRegistry(
            directMediaAdapter = directMediaAdapter,
            officialApiAdapter = officialApiAdapter,
            authorizedWebsiteAdapter = authorizedWebsiteAdapter,
            unsupportedSourceAdapter = unsupportedSourceAdapter,
        )
    }

    val sharedLinkReceiver: SharedLinkReceiver by lazy { SharedLinkReceiver() }
    val sharedLinkProcessor: SharedLinkProcessor by lazy {
        SharedLinkProcessor(securityValidator, sourceRegistry)
    }

    val settingsRepository: SettingsRepository by lazy {
        SettingsRepository(settingsDataStore, database.downloadDao())
    }
    val downloadRepository: DownloadRepository by lazy {
        DownloadRepository(database.downloadDao())
    }
    val videoLibraryRepository: VideoLibraryRepository by lazy {
        VideoLibraryRepository(database.downloadDao())
    }
    val sharedLinkRepository: SharedLinkRepository by lazy {
        SharedLinkRepository(sharedLinkProcessor, securityValidator, database.downloadDao())
    }

    val downloadScheduler: DownloadScheduler by lazy { DownloadScheduler(appContext) }
    val downloadEngine: DownloadEngine by lazy {
        DownloadEngine(
            context = appContext,
            downloadRepository = downloadRepository,
            videoLibraryRepository = videoLibraryRepository,
            settingsRepository = settingsRepository,
            storageHelper = storageHelper,
            notificationHelper = notificationHelper,
            httpExecutor = safeHttpExecutor,
            scheduler = downloadScheduler,
        )
    }
}
