---
name: crash-logs
description: Find and read the logs of a MyPB crash or stop on the simulator or on a device run from Xcode, and tell whether MyPB code or an Apple framework is at fault. Use when the user reports a crash.
---
Read-only. Look in this order:

1. Last Xcode run: ~/Library/Developer/Xcode/DerivedData/MyPB-*/Logs/Launch/Run-MyPB-<date>.xcresult (newest).
   `xcrun xcresulttool get object --legacy --path <xcresult> --format json` → runDestination (simulator or which device: the user may say "simulator" for a phone), then the consoleSessionRef / consoleLogRef ids (`--id <id>`) → read their `message` fields; show the ~30 messages before the stop.
2. Crash reports: ~/Library/Logs/DiagnosticReports/MyPB-*.ips (simulator and synced devices), ~/Library/Logs/CrashReporter/MobileDevice/<device>/. Reports of simulator daemons (tccd, routined…) killed with XPC_EXIT_REASON_SIGTERM_TIMEOUT are a simulator shutting down, not the app.
3. No report and the debugger stopped the app (console ends with __lldb_caller_function): ask the user to type `bt` in the Xcode lldb console and paste it.

Reading a backtrace: find the first frame in MyPB (MyPB.debug.dylib, file:line). Only `main` from MyPB = Apple framework. Known case: `MTLDebugDevice notifyExternalReferencesNonZeroOnDealloc` under MKMapView setFrame / VectorKit = MapKit under Xcode's Metal API Validation; it never happens to users (no validation outside Xcode).

Report: where it ran, what the app was doing, the guilty frame, whether it reaches users, and a proposed fix. Change nothing without the user's ok.
