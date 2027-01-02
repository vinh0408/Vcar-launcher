#!/bin/bash
# Test ObdParse (Java thuần) trên Mac – không cần Android SDK.
set -e
cd "$(dirname "$0")/.."
T=$(mktemp -d)
trap 'rm -rf "$T"' EXIT
javac -nowarn -encoding UTF-8 -d "$T" src/com/lamslab/launcher/CamRtsp.java src/com/lamslab/launcher/CamApi.java src/com/lamslab/launcher/CamAlbum.java test/CamTestAccess.java test/CamRtspTest.java test/CamAlbumAccess.java test/CamAlbumTest.java src/com/lamslab/launcher/CamFiles.java src/com/lamslab/launcher/CamWifi.java test/CamWifiAccess.java test/CamWifiTest.java src/com/lamslab/launcher/CamFtp.java test/CamFilesAccess.java test/CamFilesTest.java src/com/lamslab/launcher/CamTrips.java src/com/lamslab/launcher/CamBlocks.java src/com/lamslab/launcher/RetryGate.java test/CamTripsAccess.java test/CamTripsTest.java test/RetryGateAccess.java test/RetryGateTest.java src/com/lamslab/launcher/ObdParse.java src/com/lamslab/launcher/ObdbSignal.java src/com/lamslab/launcher/ObdbGlossary.java src/com/lamslab/launcher/ObdbHeader.java src/com/lamslab/launcher/ObdbPoller.java src/com/lamslab/launcher/ObdbDiff.java src/com/lamslab/launcher/FuelDte.java src/com/lamslab/launcher/ClusterExt.java src/com/lamslab/launcher/BodyState.java src/com/lamslab/launcher/SchoolRun.java src/com/lamslab/launcher/PartyGuess.java src/com/lamslab/launcher/BodyAlerts.java src/com/lamslab/launcher/Fuel.java src/com/lamslab/launcher/TripStats.java src/com/lamslab/launcher/TripLog.java src/com/lamslab/launcher/DriveScore.java src/com/lamslab/launcher/CaptureUpload.java src/com/lamslab/launcher/ObdData.java src/com/lamslab/launcher/OdoAnchor.java src/com/lamslab/launcher/ClusterOdo.java src/com/lamslab/launcher/SignalWizard.java src/com/lamslab/launcher/SysFeatures.java src/com/lamslab/launcher/BlePick.java src/com/lamslab/launcher/ObdWifi.java src/com/lamslab/launcher/CarInsights.java src/com/lamslab/launcher/EqCurve.java src/com/lamslab/launcher/RoadAlerts.java src/com/lamslab/launcher/RoadSource.java src/com/lamslab/launcher/OsmRoadSource.java test/OsmRoadSourceTest.java src/com/lamslab/launcher/ParkAlert.java src/com/lamslab/launcher/TaskProto.java src/com/lamslab/launcher/RouteGuide.java src/com/lamslab/launcher/CanListen.java src/com/lamslab/launcher/Phrases.java src/com/lamslab/launcher/BlePresence.java src/com/lamslab/launcher/CoPilot.java src/com/lamslab/launcher/SteeringKeys.java src/com/lamslab/launcher/HeadlightCoach.java src/com/lamslab/launcher/CarIll.java src/com/lamslab/launcher/DidScan.java src/com/lamslab/launcher/DteFinder.java src/com/lamslab/launcher/CarDecode.java src/com/lamslab/launcher/SignalHold.java src/com/lamslab/launcher/FreshConfirm.java src/com/lamslab/launcher/MiniJson.java src/com/lamslab/launcher/CarProfile.java test/CarProfileTest.java test/FreshConfirmTest.java test/SchoolStopTest.java test/BlePresenceTest.java test/CoPilotTest.java test/PhrasesTest.java test/CanListenTest.java test/TaskProtoTest.java test/RouteGuideTest.java test/ParkAlertTest.java test/RoadAlertsTest.java test/EqCurveTest.java test/ObdParseTest.java test/ObdbTest.java test/FuelDteTest.java test/ClusterExtTest.java test/SchoolRunTest.java test/PartyGuessTest.java test/SysFeaturesTest.java test/SilentUpdateTest.java test/BlePickTest.java test/ObdWifiTest.java test/CarInsightsTest.java test/TripLogTest.java test/DriveScoreTest.java test/CaptureUploadTest.java test/SteeringKeysTest.java test/HeadlightCoachTest.java test/CarIllTest.java test/DidScanTest.java test/DteFinderTest.java test/CarDecodeTest.java test/SignalHoldTest.java src/com/lamslab/launcher/TripFit.java test/TripFitTest.java src/com/lamslab/launcher/PowerLog.java test/PowerLogTest.java src/com/lamslab/launcher/DriveSignals.java test/LightsDecodeTest.java src/com/lamslab/launcher/RootWatch.java test/RootWatchTest.java src/com/lamslab/launcher/GreetWho.java test/GreetWhoTest.java src/com/lamslab/launcher/MusicFxLogic.java test/MusicFxLogicTest.java src/com/lamslab/launcher/AudioSpectrum.java test/AudioSpectrumTest.java src/com/lamslab/launcher/AvatarPick.java test/AvatarPickTest.java src/com/lamslab/launcher/RadioLogic.java test/RadioLogicTest.java src/com/lamslab/launcher/Lunar.java src/com/lamslab/launcher/FamilyDays.java src/com/lamslab/launcher/HolidayTheme.java src/com/lamslab/launcher/HolidayFxLogic.java test/HolidayThemeTest.java test/FamilyDaysTest.java test/HolidayFxLogicTest.java src/com/lamslab/launcher/PhotoMix.java src/com/lamslab/launcher/SideFxLogic.java test/PhotoMixTest.java test/SideFxLogicTest.java src/com/lamslab/launcher/Palette.java test/PaletteTest.java src/com/lamslab/launcher/GitHubUpdate.java test/GitHubUpdateTest.java src/com/lamslab/launcher/DriveLayout.java test/DriveLayoutTest.java src/com/lamslab/launcher/AppPairs.java test/AppPairsTest.java src/com/lamslab/launcher/VoiceRouter.java test/VoiceRouterTest.java src/com/lamslab/launcher/PerfProfile.java test/PerfProfileTest.java src/com/lamslab/launcher/AdbLocalClient.java test/AdbLocalClientTest.java src/com/lamslab/launcher/ScreenLayout.java test/ScreenLayoutTest.java src/com/lamslab/launcher/GeminiModels.java test/GeminiModelsTest.java src/com/lamslab/launcher/HomeMapConfig.java test/HomeMapConfigTest.java src/com/lamslab/launcher/FreeformBounds.java test/FreeformBoundsTest.java src/com/lamslab/launcher/EtcTracker.java test/EtcTrackerTest.java src/com/lamslab/launcher/FatigueTracker.java test/FatigueTrackerTest.java src/com/lamslab/launcher/SavedPlaces.java test/SavedPlacesTest.java src/com/lamslab/launcher/OsmMapHtml.java test/OsmMapHtmlTest.java src/com/lamslab/launcher/QuickAudio.java test/QuickAudioTest.java src/com/lamslab/launcher/VetcRoadParser.java src/com/lamslab/launcher/WazeModParser.java src/com/lamslab/launcher/CompositeRoadSource.java test/VetcRoadTest.java test/WazeModParserTest.java src/com/lamslab/launcher/ThemePresets.java test/ThemePresetsTest.java src/com/lamslab/launcher/NativeMapTiles.java test/NativeMapTilesTest.java
java -cp "$T" ObdParseTest
java -cp "$T" SysFeaturesTest
java -cp "$T" SilentUpdateTest
java -cp "$T" BlePickTest
java -cp "$T" ObdWifiTest
java -cp "$T" CarInsightsTest
java -cp "$T" EqCurveTest
java -cp "$T" RoadAlertsTest
java -cp "$T" OsmRoadSourceTest
java -cp "$T" ParkAlertTest
java -cp "$T" TaskProtoTest
java -cp "$T" RouteGuideTest
java -cp "$T" CanListenTest
java -cp "$T" PhrasesTest
java -cp "$T" BlePresenceTest
java -cp "$T" CoPilotTest
java -cp "$T" TripLogTest
java -cp "$T" DriveScoreTest
java -cp "$T" CaptureUploadTest
java -cp "$T" SteeringKeysTest
java -cp "$T" HeadlightCoachTest
java -cp "$T" CarIllTest
java -cp "$T" DidScanTest
java -cp "$T" DteFinderTest
java -cp "$T" CarDecodeTest
java -cp "$T" SignalHoldTest
java -cp "$T" ObdbTest
java -cp "$T" FuelDteTest
java -cp "$T" ClusterExtTest
java -cp "$T" SchoolRunTest
java -cp "$T" PartyGuessTest
java -cp "$T" FreshConfirmTest
java -cp "$T" SchoolStopTest
java -cp "$T" TripFitTest
java -cp "$T" PowerLogTest
java -cp "$T" RootWatchTest
java -cp "$T" LightsDecodeTest
java -cp "$T" CarProfileTest
java -cp "$T" GreetWhoTest
java -cp "$T" CamRtspTest
java -cp "$T" CamAlbumTest
java -cp "$T" CamFilesTest
java -cp "$T" CamWifiTest || exit 1
java -cp "$T" CamTripsTest
java -cp "$T" RetryGateTest
java -cp "$T" MusicFxLogicTest
java -cp "$T" AudioSpectrumTest
java -cp "$T" AvatarPickTest
java -cp "$T" RadioLogicTest
java -cp "$T" HolidayThemeTest
java -cp "$T" FamilyDaysTest
java -cp "$T" HolidayFxLogicTest
java -cp "$T" PhotoMixTest
java -cp "$T" SideFxLogicTest
java -cp "$T" com.lamslab.launcher.PaletteTest
java -cp "$T" GitHubUpdateTest
java -cp "$T" DriveLayoutTest
java -cp "$T" AppPairsTest
java -cp "$T" VoiceRouterTest
java -cp "$T" PerfProfileTest
java -cp "$T" com.lamslab.launcher.AdbLocalClientTest
java -cp "$T" ScreenLayoutTest
java -cp "$T" GeminiModelsTest
java -cp "$T" HomeMapConfigTest
java -cp "$T" FreeformBoundsTest
java -cp "$T" EtcTrackerTest
java -cp "$T" FatigueTrackerTest
java -cp "$T" SavedPlacesTest
java -cp "$T" OsmMapHtmlTest
java -cp "$T" QuickAudioTest
java -cp "$T" com.lamslab.launcher.VetcRoadTest
java -cp "$T" com.lamslab.launcher.WazeModParserTest
java -cp "$T" com.lamslab.launcher.ThemePresetsTest
java -cp "$T" com.lamslab.launcher.NativeMapTilesTest
