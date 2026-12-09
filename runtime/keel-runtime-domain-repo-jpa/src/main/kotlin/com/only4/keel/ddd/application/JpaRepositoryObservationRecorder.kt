package com.only4.keel.ddd.application

interface JpaRepositoryObservationRecorder {
    fun observeRepositoryLoad(root: Any)
}
