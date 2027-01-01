package org.wysko.midis2jam2.starter

import org.wysko.midis2jam2.manager.PerformanceManager
import org.wysko.midis2jam2.manager.camera.CameraManager
import org.wysko.midis2jam2.manager.camera.DesktopCameraManager

internal fun getCameraManager(context: PerformanceManager): CameraManager = DesktopCameraManager(context)
