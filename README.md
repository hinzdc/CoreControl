<p align="center">
  <img src="assets/core-control-banner.png" alt="Core Control — SARGAVERSE" width="560">
</p>

<p align="center">
  <img src="assets/com.sargaverse.corecontrol.review.png" alt="Core Control preview" width="320">
</p>

Core Control is a small root utility for turning individual CPU cores on and off on Android. It talks straight to the kernel through `/sys/devices/system/cpu/cpuN/online` using `su`, so what you see on the dashboard is the real state of the hardware, not a cached guess. I built it because Android gives you no way to power down a specific core when you want to save battery or keep the phone cooler, and the tools that do exist tend to hide what they are actually doing.

**Download:** [latest release APK](https://github.com/hinzdc/CoreControl/releases/latest). You need root (KernelSU, Magisk, or APatch) and Android 10 or newer.

## How it works

Every core gets its own card on the dashboard, tagged LITTLE, BIG, or PRIME so you can tell the clusters apart. Clusters are detected from the cpufreq policy `related_cpus` list, which stays correct even for offline cores — the usual `topology/cluster_id` file disappears when a core goes offline on MediaTek kernels, and that used to dump offline cores into the wrong cluster.

Tapping a card toggles only that core. Before writing anything, the app checks that the core actually supports hotplug and that turning it off would not leave fewer than two cores online or empty its whole cluster. After writing, it reads sysfs back — retrying a few times, since the kernel can lag — and only then updates the UI and the saved configuration. If the readback does not match, the app says so instead of pretending it worked.

The ALL ON and ALL OFF buttons do the same thing in bulk, one core at a time, each verified. ALL OFF always keeps CPU0 and at least one online core in every cluster, so the phone never ends up with nothing to run on. CPU0 itself is permanently protected and can never be disabled; on most kernels it does not even expose an `online` file.

Below the core grid you get the hardware summary: SoC, architecture, kernel, Android version and build, the detected clusters, and live CPU and battery temperature read from the kernel thermal zones. Every action also lands in an operation log with its latency and verification result, which makes it easy to see what the kernel actually accepted.

## Surviving a reboot

The `online` state in sysfs is volatile — the kernel brings every core back online at boot. Core Control remembers which cores you turned off and re-applies that after a reboot, once a configurable delay has passed (Now, 15s, 30s, 1m, or 2m; the default is 1m so boot and app loading run at full speed first). If you would rather have everything back online after each reboot, there is a "Restore All Cores on Boot" switch for that instead. Only transitions that were verified in sysfs are saved, so the stored profile always matches what the hardware really did.

## Updates

The app checks GitHub Releases at most once a day when it opens. If a newer version exists, a banner appears on the dashboard with the release changelog and a download button; you can also skip a version or turn the check off in Settings. A failed check (say you were offline) retries after about an hour instead of waiting a full day. This is the only thing the `INTERNET` permission is used for, and no account or token is involved.

## Things to know

Hotplug support depends on the kernel. If a core has no `online` node, the app marks it UNSUPPORTED and leaves it alone. Vendor thermal daemons (Qualcomm's thermal-engine, MediaTek's perfd, and friends) can also override sysfs values under load or throttling — when that happens the dashboard shows the real state again on the next refresh, because it never trusts its own memory over sysfs.

Turning off too many cores under heavy load can cause stutter or audio dropouts. The guards in the app keep you from the worst of it, but it is still a root tool writing directly to the kernel, so treat it that way. It is developed and tested on an ARM64 multi-cluster phone (POCO X8 Pro, Dimensity 8500 Ultra, HyperOS); other hardware should work where the kernel exposes hotplug, but I cannot promise every vendor behaves.

## Building it yourself

You need JDK 17 and the Android SDK (platform 35). The usual Gradle commands work:

```bash
./gradlew testDebugUnitTest   # unit tests
./gradlew assembleDebug       # debug APK
./gradlew assembleRelease     # release APK, signed if configured
```

Release signing reads either a `keystore.properties` file in the project root (git-ignored, see `keystore.properties.example`) or the `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS`, and `KEY_PASSWORD` environment variables. Without either, the release build comes out unsigned. There is also a `build_release.sh` that runs the tests, builds, and drops a versioned APK into `dist/`. GitHub Actions runs the unit tests and a debug build on every push.

The code is Kotlin with Jetpack Compose, split into data, domain, and presentation layers. The interesting parts are `SysfsCpuReader` (topology, clusters, thermal), `CpuRepositoryImpl` (the guarded toggle logic), and `GitHubUpdateRepository` (the update checker, no networking library — just `HttpURLConnection`).

## License

Copyright © 2026 SARGAVERSE. Licensed under the Apache License, Version 2.0 — see [LICENSE](LICENSE) or http://www.apache.org/licenses/LICENSE-2.0.
