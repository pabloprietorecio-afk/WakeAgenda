package com.wakeagenda.app.ui.components

import androidx.lifecycle.ViewModel
import com.wakeagenda.app.scenery.SceneryRepository
import com.wakeagenda.app.scenery.SkyNow
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject

/** Paisaje y cielo de ahora para toda la app (AppNav los reparte con LocalScenery y LocalSkyNow). */
@HiltViewModel
class SceneryViewModel @Inject constructor(repository: SceneryRepository, skyNow: SkyNow) : ViewModel() {
    val scene = repository.scene
    val sky = skyNow.state
}
