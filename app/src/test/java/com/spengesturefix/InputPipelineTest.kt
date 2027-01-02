package com.spengesturefix

import android.view.Surface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class InputPipelineTest {
    @Test
    fun parsesGeteventWithDevicePrefix() {
        assertEquals(
            Triple("EV_KEY", "BTN_STYLUS", "DOWN"),
            EPenInputReader.parseLine("/dev/input/event3: EV_KEY BTN_STYLUS DOWN")
        )
    }

    @Test
    fun parsesLegacySwitchLayout() {
        assertEquals(
            Triple("EV_SW", "001a", "00000001"),
            EPenInputReader.parseLine("/dev/input/event16: EV_SW SW 001a 00000001")
        )
    }

    @Test
    fun ignoresSynchronisationEvents() {
        val event = EPenInputReader.parseLine("EV_SYN SYN_REPORT 00000000")
        assertEquals(Triple("EV_SYN", "SYN_REPORT", "00000000"), event)
    }

    @Test
    fun findsDigitizerDevicesFromProcInputFormat() {
        val proc = """
            I: Bus=0018 Vendor=0000 Product=0000 Version=0000
            N: Name="sec_e-pen"
            H: Handlers=kbd mouse0 event3 cpufreq

            N: Name="w1"
            H: Handlers=event16
        """.trimIndent()
        assertEquals("/dev/input/event3", EventDeviceFinder.findDevicePathFromInput(proc, "sec_e-pen"))
        assertEquals("/dev/input/event16", EventDeviceFinder.findDevicePathFromInput(proc, "w1"))
    }

    @Test
    fun findsDigitizerDevicesFromGeteventCapabilitiesFormat() {
        val getevent = """
            add device 1: /dev/input/event16
              name:     "w1"
              events:
                SW  (0005): 001a
            add device 2: /dev/input/event3
              name:     "sec_e-pen"
              events:
                KEY (0001): BTN_STYLUS
        """.trimIndent()
        assertEquals("/dev/input/event3", EventDeviceFinder.findDevicePathFromGetevent(getevent, "sec_e-pen"))
        assertEquals("/dev/input/event16", EventDeviceFinder.findDevicePathFromGetevent(getevent, "w1"))
    }

    @Test
    fun decodesInsertionSwitchWithoutTouchingDigitizer() {
        assertEquals(
            PenPresenceState.REMOVED,
            PenPresenceDecoder.decode("EV_SW", "SW_001A", "00000001")
        )
        assertEquals(
            PenPresenceState.INSERTED,
            PenPresenceDecoder.decode("EV_SW", "001a", "00000000")
        )
        assertEquals(
            PenPresenceState.REMOVED,
            PenPresenceDecoder.decode("EV_SW", "001a", "NG")
        )
        assertEquals(
            PenPresenceState.INSERTED,
            PenPresenceDecoder.decode("EV_SW", "001a", "OK")
        )
        assertNull(PenPresenceDecoder.decode("EV_KEY", "BTN_TOUCH", "DOWN"))
    }

    @Test
    fun normalizesScreenResolutionToLandscape() {
        assertEquals(1920 to 1080, TabletConfig.normalizeScreenResolution(1080, 1920))
        assertEquals(2560 to 1440, TabletConfig.normalizeScreenResolution(2560, 1440))
        assertEquals(null, TabletConfig.normalizeScreenResolution(0, 1080))
    }

    @Test
    fun mapsNaturalPenAxesToLandscapeDisplay() {
        assertEquals(.75f, TabletConfig.mapCoordinates(.25f, .75f, Surface.ROTATION_90).first, .0001f)
        assertEquals(.75f, TabletConfig.mapCoordinates(.25f, .75f, Surface.ROTATION_90).second, .0001f)
        assertEquals(.25f, TabletConfig.mapCoordinates(.25f, .75f, Surface.ROTATION_270).first, .0001f)
        assertEquals(.25f, TabletConfig.mapCoordinates(.25f, .75f, Surface.ROTATION_270).second, .0001f)
    }

    @Test
    fun tabletButtonActionIsIndependentFromNormalGestureBindings() {
        assertEquals(TabletButtonFlags(true, false, false), mapPenButtonAction(PenButtonAction.RIGHT_CLICK, true))
        assertEquals(TabletButtonFlags(false, true, false), mapPenButtonAction(PenButtonAction.MIDDLE_CLICK, true))
        assertEquals(TabletButtonFlags(false, false, true), mapPenButtonAction(PenButtonAction.ERASER, true))
        assertEquals(TabletButtonFlags(false, false, false), mapPenButtonAction(PenButtonAction.DISABLED, true))
        assertEquals(TabletButtonFlags(false, false, false), mapPenButtonAction(PenButtonAction.RIGHT_CLICK, false))
    }

    @Test
    fun landscapeRotationUsesDisplayBoundsWhenRotationIsZero() {
        assertEquals(Surface.ROTATION_90, TabletConfig.landscapeRotation(Surface.ROTATION_0, 1080, 1920))
        assertEquals(Surface.ROTATION_0, TabletConfig.landscapeRotation(Surface.ROTATION_0, 1920, 1080))
        assertEquals(Surface.ROTATION_270, TabletConfig.landscapeRotation(Surface.ROTATION_270, 1080, 1920))
    }

    @Test
    fun tabletMetadataIsLineDelimitedAndExplicit() {
        assertEquals(
            "#SPEN_TABLET 1 1920 1080 1 landscape\n",
            TabletNetworkServer.metadataLine(1920, 1080, Surface.ROTATION_90, "landscape")
        )
    }

    @Test
    fun marksPenInsertedOnlyAfterMoreThanFiveSecondsWithoutInput() {
        assertEquals(false, SPenGestureService.isPenIdle(5_000L, 1L))
        assertEquals(false, SPenGestureService.isPenIdle(6_000L, 1_000L))
        assertEquals(true, SPenGestureService.isPenIdle(6_001L, 1_000L))
        assertEquals(false, SPenGestureService.isPenIdle(5_001L, 0L))
    }

    @Test
    fun digitizerSleepsOnlyWhenSwitchConfirmsPenStored() {
        // Switch says INSERTED and input idle past 5s: safe to park.
        assertEquals(true, SPenGestureService.shouldSleepDigitizer(6_100L, 1_000L, true))
        // Pen active recently: never sleep.
        assertEquals(false, SPenGestureService.shouldSleepDigitizer(6_000L, 5_500L, true))
        // Switch says REMOVED (pen in use): never park — nothing would wake it.
        assertEquals(false, SPenGestureService.shouldSleepDigitizer(600_000L, 1_000L, false))
        // Presence unknown (no working switch): never park.
        // (modeled by penPresent=false) — covered above.
        // No input ever recorded: never sleep.
        assertEquals(false, SPenGestureService.shouldSleepDigitizer(600_000L, 0L, true))
    }

    @Test
    fun idleFallbackNeverOverridesASwitchThatHasSpoken() {
        // Switchless ROM: the 5s idle rule is the only presence source.
        assertEquals(
            true,
            SPenGestureService.shouldInferInsertedFromIdle(600_000L, 1_000L, PenPresenceState.UNKNOWN)
        )
        // Same clock, not idle yet: never infer.
        assertEquals(
            false,
            SPenGestureService.shouldInferInsertedFromIdle(6_000L, 5_500L, PenPresenceState.UNKNOWN)
        )
        // The Note 20 case: the switch just reported REMOVED, the reader had
        // been parked and lastInputAt is minutes old. The idle rule must not
        // undo the extraction one watchdog tick later.
        assertEquals(
            false,
            SPenGestureService.shouldInferInsertedFromIdle(600_000L, 1_000L, PenPresenceState.REMOVED)
        )
        assertEquals(
            false,
            SPenGestureService.shouldInferInsertedFromIdle(600_000L, 1_000L, PenPresenceState.INSERTED)
        )
    }

    @Test
    fun legacyActivityPromotesExtractionOnlyWithoutLiveSwitch() {
        // Switch-silent ROM (Note 3): pen input marks the pen extracted.
        assertEquals(true, SPenGestureService.shouldPromoteActivityToRemoved(PenPresenceState.INSERTED, false))
        assertEquals(true, SPenGestureService.shouldPromoteActivityToRemoved(PenPresenceState.UNKNOWN, false))
        assertEquals(false, SPenGestureService.shouldPromoteActivityToRemoved(PenPresenceState.REMOVED, false))
        // Live switch seen (Note 20): the switch is the only authority.
        assertEquals(false, SPenGestureService.shouldPromoteActivityToRemoved(PenPresenceState.INSERTED, true))
        assertEquals(false, SPenGestureService.shouldPromoteActivityToRemoved(PenPresenceState.UNKNOWN, true))
        assertEquals(false, SPenGestureService.shouldPromoteActivityToRemoved(PenPresenceState.REMOVED, true))
    }

    @Test
    fun presenceEventsComeOnlyFromTheSlotSwitch() {
        // Real switch events (all spellings seen in the wild).
        assertEquals(true, SPenGestureService.isPresenceEvent("EV_SW", "SW_001A"))
        assertEquals(true, SPenGestureService.isPresenceEvent("EV_SW", "001a"))
        assertEquals(true, SPenGestureService.isPresenceEvent("EV_SW", "SW_PEN_INSERTED"))
        // Ordinary digitizer activity must never flip presence.
        assertEquals(false, SPenGestureService.isPresenceEvent("EV_KEY", "BTN_TOUCH"))
        assertEquals(false, SPenGestureService.isPresenceEvent("EV_ABS", "ABS_PRESSURE"))
        assertEquals(false, SPenGestureService.isPresenceEvent("EV_KEY", "BTN_TOOL_PEN"))
        assertEquals(false, SPenGestureService.isPresenceEvent("EV_SYN", "SYN_REPORT"))
    }

    @Test
    fun normalizesDeviceRanges() {
        assertEquals(0f, TabletInputCapture.normalize(10, 10, 101), 0.0001f)
        assertEquals(1f, TabletInputCapture.normalize(101, 10, 101), 0.0001f)
        assertEquals(.5f, TabletInputCapture.normalize(55, 10, 100), 0.0001f)
    }

    @Test
    fun parsesHexAndSymbolicValues() {
        assertEquals(10, TabletInputCapture.parseValue("0000000a"))
        assertEquals(1, TabletInputCapture.parseValue("DOWN"))
        assertEquals(0, TabletInputCapture.parseValue("UP"))
        assertEquals(true, TabletInputCapture.isDown("00000001"))
        assertEquals(false, TabletInputCapture.isDown("00000000"))
    }

    @Test
    fun findsPenSwitchOnDigitizerNodeForNote20() {
        // Galaxy Note 20 (c1s) on LineageOS: there is no dedicated w1 device,
        // and SW_PEN_INSERTED is exposed on the sec_e-pen digitizer node.
        val getevent = """
            add device 1: /dev/input/event4
              name:     "gpio-keys"
              events:
                KEY (0001): KEY_VOLUMEUP
            add device 2: /dev/input/event3
              name:     "sec_e-pen"
              events:
                ABS (0003): ABS_X
                SW  (0005): SW_PEN_INSERTED
        """.trimIndent()
        assertEquals("/dev/input/event3", EventDeviceFinder.findPenSwitchDevicePathFromGetevent(getevent))
        assertNull(EventDeviceFinder.findDevicePathFromGetevent(getevent, "w1"))
    }

    @Test
    fun returnsNullWhenNoDeviceReportsPenSwitch() {
        val getevent = """
            add device 1: /dev/input/event3
              name:     "sec_e-pen"
              events:
                ABS (0003): ABS_X
        """.trimIndent()
        assertNull(EventDeviceFinder.findPenSwitchDevicePathFromGetevent(getevent))
    }

    @Test
    fun pressureClampHonoursDeadZone() {
        assertEquals(0f, PressureCurve.applyWithClamp(.1f, PressureCurveType.LINEAR, .2f, .9f, null), .0001f)
        assertEquals(1f, PressureCurve.applyWithClamp(1f, PressureCurveType.LINEAR, .2f, .9f, null), .0001f)
        assertEquals(.5f, PressureCurve.applyWithClamp(.55f, PressureCurveType.LINEAR, .1f, 1f, null), .0001f)
    }
}
