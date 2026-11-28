# 项目结构说明

这是一个 Minecraft 26.3 的 Fabric + NeoForge 双加载器项目。当前 RC 迁移只验证 Fabric；NeoForge 源码同步迁移，等待兼容 26.3 的加载器发布后再编译验证。源码统一放在根目录的 `src` 下，通过 source set 区分共享代码和平台胶水代码。

## 目录约定

- `src/main/java`：共享代码。这里应只放不直接依赖 Fabric API 或 NeoForge API 的代码，包括原版 Minecraft 逻辑、飞行/动画/模型/物品行为、共享命令执行逻辑，以及小型跨平台抽象。
- `src/main/resources`：共享资源。两个加载器都会打包。
- `src/test/java`：单元测试。目前覆盖 `FlightSpeedAntiCheat` 和 `WingsConfigDefaults`。
- `src/fabric/java`：Fabric 专用入口、注册、事件、网络、mixin 胶水和 Fabric API 适配。
- `src/fabric/resources`：Fabric 专用资源，例如 `fabric.mod.json`、Fabric mixin 配置等。
- `src/neoforge/java`：NeoForge 专用入口、DeferredRegister、事件订阅、网络注册和 NeoForge API 适配。
- `src/neoforge/resources`：NeoForge 专用资源，例如 NeoForge mixin 配置等。
- `src/neoforge/templates`：NeoForge metadata 模板（`META-INF/neoforge.mods.toml`）。
- `fabric`、`neoforge`：Gradle 子项目。只描述构建配置，不放业务源码。

## 共享层规则

- 新增不依赖加载器 API 的类，优先放入 `src/main/java`。
- Fabric/NeoForge 目录只保留平台生命周期、注册表、事件总线、网络通道、配置文件格式、mixin 差异等必须分叉的代码。
- 两边逻辑相同但入口 API 不同的功能，应先抽到 `src/main/java`，平台类只传入回调或适配器。
- 共享代码可以引用两边都实现的同包同名平台 facade（例如 `cc.lvjia.wings.server.item.WingsItems`、
  `cc.lvjia.wings.server.flight.Flights`），但这些 facade 的公共方法/字段应保持两边一致，并且不能把 Fabric API
  或 NeoForge API 类型泄漏到 `src/main/java` 的公共签名中。
- Fabric/NeoForge 同相对路径文件允许不同实现；这类文件通常应只承载注册、事件订阅、网络收发、能力/attachment
  存储和配置格式适配。若差异只剩纯业务逻辑，应继续下沉到 `src/main/java`。
- 现有共享抽象包括：
  - `cc.lvjia.wings.WingsCore`：mod id、资源定位、翅膀注册清单和默认翅膀实现。
  - `cc.lvjia.wings.util`：通用工具（`NBTSerializer`、`MathH`、`Access`、`CubicBezier`、`FloatConsumer`）。
  - `cc.lvjia.wings.mixin`：共享 mixin（`ServerPlayerMixin`、`PlayerMixin`、`LivingEntityMixin`、
    `PlayerRendererMixin`、`PlayerModelMixin`、`ServerGamePacketListenerImplMixin`、
    `client.LivingEntityRendererAccessor`）。
  - `cc.lvjia.wings.server.FlightListenerSupport`：服务端飞行监听和同步触发逻辑。
  - `cc.lvjia.wings.server.ServerEventActions`：服务端事件的共享业务动作。
  - `cc.lvjia.wings.server.command.WingsCommandActions`：`/wings` 命令的实际执行逻辑。
  - `cc.lvjia.wings.server.flight`：飞行核心——`Flight` 接口与 `FlightDefault` 实现、
    `FlightEventSupport`（克隆/维度切换/登录/追踪）、`FlightStateReset`（旁观者清理）、
    动画引擎（`FlightAnimationEngine`、`FlightAnimationRules`、`FlightAnimationState`、
    `FlightAnimationTracker`）、反作弊（`FlightSpeedAntiCheat`、`FlightMovementChecks`）。
  - `cc.lvjia.wings.server.apparatus`：飞行器具抽象（`FlightApparatus`、`SimpleFlightApparatus`、
    `BuffedFlightApparatus`）。
  - `cc.lvjia.wings.server.item`：物品行为（`WingsItemCatalog`、`WingsBottleItem`、
    `WingsBottleActions`、`BatBloodBottleItem`、`WingSettings`）。
  - `src/main/resources/data/wings/recipe/brewing`：两平台共享的原版 JSON 酿造配方，替代旧酿造注册和 mixin。
  - `cc.lvjia.wings.server.effect.WingedEffect`：翅膀药水效果。
  - `cc.lvjia.wings.server.net`：共享网络协议（`Message`、`MessageRequestFlightSync`、`ControlFlyingMessageHandler`、`FlightSyncRequestHandler`）。
  - `cc.lvjia.wings.server.dreamcatcher.InSomniable`：梦境捕获能力接口。
  - `cc.lvjia.wings.server.config`：跨加载器配置（`WingsConfigDefaults` 默认值/范围/clamp、
    `FlightAntiCheatSettings` 反作弊配置）。
  - `cc.lvjia.wings.server.asm.BodyRotationHookSupport`：mixin/hook 后的共享行为。
  - `cc.lvjia.wings.client.ClientEventHandlerSupport`、`ClientFlightListenerSupport`、
    `ClientFlightInputActions`：客户端事件、按键的共享逻辑。
  - `cc.lvjia.wings.client.net.ClientFlightSyncApplier`：客户端飞行同步应用。
  - `cc.lvjia.wings.client.flight`：客户端飞行动画（`Animator`、`AnimatorAvian`、
    `AnimatorInsectoid`、`FlightView`/`FlightViews`/`FlightViewDefault`、
    `FlightPoseSupport`、`FlightAnimationVisuals`、`RotationAngles`）。
  - `cc.lvjia.wings.client.model`：翅膀模型（`ModelWings`、`ModelWingsAvian`、
    `ModelWingsInsectoid`、`Model3DTexture`）。
  - `cc.lvjia.wings.client.renderer`：共享渲染（`WingsLayerRenderer`、`LayerCapeWings`、
    `SodiumBypassVertexConsumer`）。
  - `cc.lvjia.wings.client.apparatus.WingForm`、`cc.lvjia.wings.client.WingFormRegistrar`：
    翅膀外观形态注册。
  - `cc.lvjia.wings.client.audio.WingsSound`：翅膀音效。
  - `cc.lvjia.wings.client.hooks.ClientRenderHookSupport`、`ItemInHandHookSupport`：
    客户端 mixin/hook 后的共享行为。

## 构建与验证
- 双平台完整验证命令：`.\gradlew.bat build`（Fabric + NeoForge 26.3.0.1-beta）。快照 / RC 期间可用
  `-PfabricOnly=true` 跳过 NeoForge 配置。
- `gradle.properties` 里的 `neoForge.neoFormRuntime.version=2.0.31` 是当前必需的覆盖：ModDevGradle
  默认的 NeoForm 运行时 2.0.18 内置旧版 JST，无法对 `net.minecraft.core.HolderSet$1` 这类匿名类应用 AT，
  会导致 `:neoforge:createMinecraftArtifacts` 重编译 Minecraft 源码失败。升级 ModDevGradle 后应重新评估是否仍需要。
- 无窗口迁移验证：`.\gradlew.bat -PfabricOnly=true -I scripts/verify-fabric-migration.gradle :fabric:migrationSmoke`。
  实际验证 Fabric Mixin 变换、两种翅膀模型和酿造配方；不替代进世界后的视觉和联机测试。
- 编译需要 JDK 25
- 结构漂移快速检查：`.\gradlew.bat reportPlatformSourceDrift`，输出在
  `build/reports/platform-source-drift.txt`。这个报告用于定位同路径平台文件和同名异路径文件；看到同路径差异不代表必须合并，
  需要按上面的平台 facade 规则判断是否还有业务逻辑可下沉。
- 双平台编译、测试并产出 jar 只代表 API 兼容；NeoForge 进世界后的运行验证仍需人工完成。
- 参考工程和本地依赖目录只作对照，不应纳入版本控制；`.gitignore` 已排除 `NeoForge-26.1.x/`、
  `NeoForge-26.2.x/`、`minecraft_client_26.1.2/`、`minecraft_client_26.2/`、`minecraft_client_26.3/`、
  `fabric-api-26.1.2/`、`fabric-api-26.2/` 等目录。
