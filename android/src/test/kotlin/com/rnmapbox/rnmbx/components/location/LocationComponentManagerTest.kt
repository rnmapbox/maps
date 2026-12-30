package com.rnmapbox.rnmbx.components.location

import android.content.Context
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import androidx.lifecycle.Lifecycle
import com.mapbox.maps.plugin.LocationPuck2D
import com.mapbox.maps.plugin.Plugin
import com.mapbox.maps.plugin.delegates.MapPluginProviderDelegate
import com.mapbox.maps.plugin.locationcomponent.LocationComponentPlugin
import com.mapbox.maps.plugin.locationcomponent.LocationProvider
import com.mapbox.maps.plugin.locationcomponent.generated.LocationComponentSettings
import com.rnmapbox.rnmbx.components.mapview.RNMBXMapView
import com.rnmapbox.rnmbx.location.LocationManager
import org.junit.jupiter.api.Assertions.*
import org.junit.jupiter.api.Test
import org.mockito.Mockito
import org.mockito.kotlin.*

class LocationComponentManagerTest {
    private class Fixture {
        val location: LocationComponentPlugin = mock()
        val provider: MapPluginProviderDelegate = mock()
        val map: RNMBXMapView = mock()
        val locationManager: LocationManager = mock()
        var settings = LocationComponentSettings.Builder(LocationPuck2D()).build()
        val manager: LocationComponentManager

        init {
            whenever(provider.getPlugin<LocationComponentPlugin>(Plugin.MAPBOX_LOCATION_COMPONENT_PLUGIN_ID))
                .thenReturn(location)
            whenever(map.mapPlugins).thenReturn(provider)
            whenever(map.getLifecycleState()).thenReturn(Lifecycle.State.STARTED)
            doAnswer { invocation ->
                val update = invocation.getArgument<LocationComponentSettings.Builder.() -> Unit>(0)
                settings = settings.toBuilder().apply(update).build()
                null
            }.whenever(location).updateSettings(any())
            manager = LocationComponentManager(map, mock<Context>(), locationManager)
        }
    }

    private fun withManager(test: Fixture.() -> Unit) {
        Mockito.mockStatic(Color::class.java).use {
            Mockito.mockStatic(Looper::class.java).use {
                Mockito.mockConstruction(Handler::class.java).use {
                    Fixture().test()
                }
            }
        }
    }

    @Test
    fun `hidden puck stays disabled until following starts and stops again`() = withManager {
        manager.showNativeUserLocation(true, visible = false)
        assertFalse(settings.enabled)
        verify(locationManager, never()).startCounted()

        manager.setFollowLocation(true)
        assertTrue(settings.enabled)
        verify(locationManager).startCounted()

        manager.setFollowLocation(false)
        assertFalse(settings.enabled)
        verify(locationManager).stopCounted()
    }

    @Test
    fun `hiding a puck preserves active following`() = withManager {
        manager.showNativeUserLocation(true, visible = true)
        manager.setFollowLocation(true)
        manager.showNativeUserLocation(true, visible = false)
        assertTrue(settings.enabled)
        verify(locationManager, never()).stopCounted()
    }

    @Test
    fun `repeated hide show cycles balance location subscriptions`() = withManager {
        repeat(20) {
            manager.showNativeUserLocation(true, visible = true)
            assertTrue(settings.enabled)
            manager.showNativeUserLocation(true, visible = false)
            assertFalse(settings.enabled)
        }
        verify(locationManager, times(20)).startCounted()
        verify(locationManager, times(20)).stopCounted()
    }

    @Test
    fun `puck shown while the map is detached is enabled when the map attaches again`() = withManager {
        whenever(map.getLifecycleState()).thenReturn(Lifecycle.State.CREATED)
        manager.showNativeUserLocation(true, visible = true)
        assertFalse(settings.enabled)
        verify(locationManager, never()).startCounted()

        whenever(map.getLifecycleState()).thenReturn(Lifecycle.State.STARTED)
        manager.onAttachedToWindow()
        assertTrue(settings.enabled)
        verify(locationManager).startCounted()
    }

    @Test
    fun `puck removed while the map is detached is disabled when the map attaches again`() = withManager {
        val locationProvider: LocationProvider = mock()
        whenever(location.getLocationProvider()).thenReturn(locationProvider)
        manager.showNativeUserLocation(true, visible = true)
        assertTrue(settings.enabled)
        clearInvocations(location)

        whenever(map.getLifecycleState()).thenReturn(Lifecycle.State.CREATED)
        manager.showNativeUserLocation(false, visible = true)
        verify(locationManager).stopCounted()
        verify(locationProvider, never()).registerLocationConsumer(any())

        whenever(map.getLifecycleState()).thenReturn(Lifecycle.State.STARTED)
        manager.onAttachedToWindow()
        assertFalse(settings.enabled)
        inOrder(locationProvider, location) {
            verify(locationProvider).registerLocationConsumer(any())
            verify(location).updateSettings(any())
        }
    }

    @Test
    fun `puck removed and shown again while the map is detached restarts location updates`() = withManager {
        manager.showNativeUserLocation(true, visible = true)

        whenever(map.getLifecycleState()).thenReturn(Lifecycle.State.CREATED)
        manager.showNativeUserLocation(false, visible = true)
        manager.showNativeUserLocation(true, visible = true)

        whenever(map.getLifecycleState()).thenReturn(Lifecycle.State.STARTED)
        manager.onAttachedToWindow()
        assertTrue(settings.enabled)
        verify(locationManager, times(2)).startCounted()
        verify(locationManager, times(1)).stopCounted()
    }

    @Test
    fun `attaching without changes made while detached leaves the location component alone`() = withManager {
        manager.showNativeUserLocation(true, visible = true)
        clearInvocations(location, locationManager)

        manager.onAttachedToWindow()
        verify(location, never()).updateSettings(any())
        verifyNoInteractions(locationManager)
    }

}
