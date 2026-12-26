# Dependency review for Command Atlas 1.2.2

The Windows build staged 12 JARs including the application. The installer contains a SHA-256 inventory in app/notices/jars.sha256 and separate notices for runtime libraries. The bundling script examines the staged JARs after any release substitutions. It stops on missing license text, an unrecognized library family or an unexpected JavaFX module or version.

| Component | Observed in this build | Evidence and remaining review |
| --- | --- | --- |
| Java runtime | 25.0.5.1, 25 modules | The linked runtime includes module-specific legal files under runtime/legal. Record the exact vendor build and verify corresponding source availability for each release. |
| OpenJFX | 25.0.1 base, controls and graphics | The Maven JARs lacked notices. The matching SDK notices are included separately. [OpenJFX licensing](https://openjfx.io/) describes the GPL and Classpath Exception. |
| JNA and JNA Platform | 5.17.0 | Both META-INF/LICENSE files declare Apache-2.0 OR LGPL-2.1-or-later. The publisher must document the terms used and account for native components. |
| Jackson | annotations 2.23, core and databind 3.3.0 | JARs carry Apache 2.0 licenses and NOTICE files. The core JAR includes additional parser notices. All are copied into the image. |
| JUnit Jupiter | 6.0.2 | Test scope only. No JUnit JAR was staged. |

The [Gluon JavaFX SDK](https://download2.gluonhq.com/openjfx/25.0.1/openjfx-25.0.1_windows-x64_bin-sdk.zip) archive used for notices had SHA-256 `39E5BF08C51578D55CCE4832FC61C0FAA477DDED0E31BB85393A4049E6C62F48`. The legal folders for javafx.base, javafx.controls and javafx.graphics supplied six distinct files. Identical files were compared by digest and included once. The unrelated 27.x SDK in the workspace was not used. Verify platform-specific notices against matching Linux and macOS SDKs before release.

This is an inventory and notice review. It does not establish redistribution clearance, vulnerability status or Store approval. Review native runtime redistributables, corresponding source obligations, signed dependency provenance, and the application's own license with the publisher. No license for Command Atlas itself was selected. Keep release JAR hashes, certificate details, third-party notices and source links alongside each approved installer.
