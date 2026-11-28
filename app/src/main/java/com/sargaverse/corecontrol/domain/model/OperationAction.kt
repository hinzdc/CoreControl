package com.sargaverse.corecontrol.domain.model

enum class OperationAction {
    TOGGLE_ON,
    TOGGLE_OFF,
    BULK_ALL_ON,
    BULK_ALL_OFF,
    BOOT_RESTORE,
    /** Boot service re-applied the saved offline-core set (restore-all OFF). */
    BOOT_APPLY_SAVED,
    REFRESH
}
