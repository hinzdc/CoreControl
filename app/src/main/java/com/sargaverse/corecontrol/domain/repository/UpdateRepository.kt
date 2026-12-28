package com.sargaverse.corecontrol.domain.repository

import com.sargaverse.corecontrol.domain.model.AppUpdate

/**
 * Checks whether a newer CoreControl release exists.
 *
 * Implementations must fail quietly: any network or parsing problem is
 * reported as [Result.failure] so the caller can simply stay silent
 * instead of bothering the user while offline.
 */
interface UpdateRepository {

    /**
     * Returns the latest published release when it is newer than
     * [currentVersion], or null when the installed version is current.
     */
    suspend fun checkForUpdate(currentVersion: String): Result<AppUpdate?>
}
