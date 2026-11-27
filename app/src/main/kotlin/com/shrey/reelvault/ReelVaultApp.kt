package com.shrey.reelvault

import android.app.Application
import com.shrey.reelvault.core.RuleCategorizer
import com.shrey.reelvault.data.Backup
import com.shrey.reelvault.data.MediaStorage
import com.shrey.reelvault.data.Prefs
import com.shrey.reelvault.data.ReelDatabase
import com.shrey.reelvault.data.ReelRepository
import com.shrey.reelvault.fetch.Downloader
import com.shrey.reelvault.fetch.ReelExtractor
import com.shrey.reelvault.fetch.SaveWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Hand-wired dependencies: small app, one module, no DI framework needed. */
class ReelVaultApp : Application() {
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    val database by lazy { ReelDatabase.build(this) }
    val storage by lazy { MediaStorage(this) }
    val repository by lazy { ReelRepository(database, storage, RuleCategorizer) }
    val prefs by lazy { Prefs(this) }
    val extractor by lazy { ReelExtractor(this) }
    val backup by lazy { Backup(database, repository, storage) }
    val downloader by lazy { Downloader { extractor.userAgent } }

    override fun onCreate() {
        super.onCreate()
        // Work interrupted by a crash or force-stop resumes; WorkManager keeps
        // pending work itself, this catches rows left mid-flight.
        appScope.launch {
            val wifi = prefs.settings.first().wifiOnly
            repository.recategorizeAll()
            repository.dao.stuckIds().forEach { SaveWorker.enqueue(this@ReelVaultApp, it, wifi) }
        }
    }

    fun fetch(reelId: String, replace: Boolean = false) {
        appScope.launch {
            SaveWorker.enqueue(this@ReelVaultApp, reelId, prefs.settings.first().wifiOnly, replace)
        }
    }
}
