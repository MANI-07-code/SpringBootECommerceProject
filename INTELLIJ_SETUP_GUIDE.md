# IntelliJ IDEA 2025.3.3

For Phase 4 reimport pom.xml using Java 17. Run ShopFlowTests with SHOP_TEST_PORT unset to use H2. Leave the permanent learning database on its approved version. Use a fresh isolated Docker project for V11 and [review its migration steps](PHASE_4_MIGRATION_PLAN.md) before changing run configurations.

The Windows project uses Microsoft JDK 17.0.18 and Maven Wrapper 3.9.16. The terminal and Docker path were exercised. IDE clicks and remote attachment have not been observed.

1. File → Open → select pom.xml → Open as Project. Check that the status bar shows codex/phase-3-backend-consolidation.
2. File → Project Structure → Project → SDK → Add SDK → JDK. Select the ms-17.0.18 directory under your home .jdks. Set language level 17. Under Modules → Dependencies choose Project SDK.
3. Settings → Build, Execution, Deployment → Build Tools → Maven → Maven home → Use Maven wrapper. Select Project JDK in Runner and Importing. Open View → Tool Windows → Maven → Reload All Maven Projects.
4. Settings → Build, Execution, Deployment → Compiler → Annotation Processors → Enable annotation processing if Lombok symbols are missing. Confirm Lombok support under Plugins. Wait for indexing.
5. Open ShopFlowTests. Click the gutter next to catalogAndOwnedOrderDetails and select Debug for an isolated H2 exercise now. No secrets or external services are required. Use F8 to step over, F7 to enter and F9 to resume.
6. For the full app today use the terminal and [Compose](DOCKER_SETUP_GUIDE.md). The main class is com.springBoot.ecommerce.ECommerceApplication. A green arrow alone cannot load Windows DPAPI values.
7. After an approved migration, start Redis and Kafka in their dedicated shell as shown in [local setup](LOCAL_SETUP_GUIDE.md). In a fresh terminal at the root build with JDK 17, then run `pwsh -NoProfile -File scripts/run-local.ps1 -DebugShop`. Use the default profile. Do not select test.
8. Run → Edit Configurations → + → Remote JVM Debug. Name it Shop Windows attach. Select Attach, Socket, 127.0.0.1, port 5005. Leave Store as project file unchecked. Apply → OK → Debug. The JVM waits for attachment before startup. Debug sockets provide powerful access, so close the launcher after use.
9. Check http://127.0.0.1:18095/actuator/health for UP. Break at AuthTokenFilter, Sessions.rotate, OrderTransactions.reserveCheckout, Journal.emit and Inbox.accept. Inspect state transitions and IDs without copying secrets. For normal launch omit -DebugShop.

If the jar is missing, use the wrapper's clean verify goal. If the script says Migration required, use the isolated stack. Never bypass the guard. A refused debug connection usually means the app was launched without -DebugShop, another process owns 5005, or the database preflight failed.
