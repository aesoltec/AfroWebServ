package com.example.data

import kotlinx.coroutines.flow.Flow

class AppRepository(
    private val routerDao: RouterDao,
    private val antennaDao: AntennaDao,
    val preferences: PreferencesStore,
) {
    val routers: Flow<List<RouterEntity>> = routerDao.observeAll()
    val antennas: Flow<List<AntennaEntity>> = antennaDao.observeAll()
    val settings: Flow<AppSettings> = preferences.settings

    suspend fun saveRouter(router: RouterEntity): Long =
        if (router.id == 0L) routerDao.insert(router) else {
            routerDao.update(router.copy(updatedAt = System.currentTimeMillis()))
            router.id
        }

    suspend fun deleteRouter(id: Long) = routerDao.deleteById(id)

    suspend fun getAllRoutersOnce(): List<RouterEntity> = routerDao.getAllOnce()

    suspend fun importRouters(list: List<RouterEntity>, replaceExisting: Boolean): Int {
        var imported = 0
        for (item in list) {
            val existing = routerDao.findBySessionName(item.sessionName)
            if (existing != null) {
                if (replaceExisting) {
                    routerDao.update(item.copy(id = existing.id, updatedAt = System.currentTimeMillis()))
                    imported++
                }
            } else {
                routerDao.insert(item.copy(id = 0, updatedAt = System.currentTimeMillis()))
                imported++
            }
        }
        return imported
    }

    suspend fun saveAntenna(antenna: AntennaEntity): Long =
        if (antenna.id == 0L) antennaDao.insert(antenna) else {
            antennaDao.update(antenna)
            antenna.id
        }

    suspend fun updateAntennaStatus(id: Long, online: Boolean, latencyMs: Int?) {
        antennaDao.updateStatus(id, online, latencyMs, System.currentTimeMillis())
    }

    suspend fun updateAntennaSignal(id: Long, signalDbm: Int?, noiseFloorDbm: Int?, ccqPercent: Int?) {
        antennaDao.updateSignalMetrics(id, signalDbm, noiseFloorDbm, ccqPercent, System.currentTimeMillis())
    }

    suspend fun deleteAntenna(id: Long) = antennaDao.deleteById(id)
}
