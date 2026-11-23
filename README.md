# getbackres（把材质还给我）

Fabric 客户端模组，为旧 `maino/1` 材质包恢复 GUI 贴图扩展和受限的帧图集动画。

## 版本与下载

| Git 分支 | Minecraft | 最低 Fabric Loader | Java |
|---|---|---|---|
| `main` | 26.2 | 0.18.4 | 25+ |
| `26.3` | 26.3 | 0.19.5 | 25+ |

当前分支：**26.3 / Minecraft 26.3**。两个版本分别维护和编译，不通用。无需 Fabric API。

从 [Releases](https://github.com/kyeitk/getbackres/releases) 下载对应 Minecraft 版本的模组 JAR，放入游戏 `mods` 目录。升级时移除旧版 JAR，重启客户端。

## 材质包使用

启用需要兼容的基础材质包。

支持同包参数读取、颜色标记驱动的几何扩展和位移、GUI 批处理顶点相位修正。网格动画支持顺序及往返播放，读取原包的 `frames`、`turn`、`speed`、`zfdf`、`onesize`、`anivertex`，使用原生 `Globals.GameTime` 选择帧和图集 UV。

这不是通用 GLSL 翻译器。随机帧模式、复杂宏、外部条件及未知控制流程会被拒绝，日志会给出原因。拒绝接管后保留原 shader，不保证旧 shader 自身兼容当前游戏。大尺寸帧图集需要相应显存与内存。

## 资源包协议

推荐在包内提供 `assets/xbutfly/legacy_gui_ext.json`：

```json
{
  "schema": 1,
  "mode": "maino/1",
  "params": "auto",
  "params_file": "minecraft:shaders/include/maino.glsl",
  "targets": ["minecraft:core/position_tex_color"]
}
```

没有显式标记时，可识别同包 maino 文件开头的已知作者签名。参数仅从标记所属包读取；不会把另一个包的同路径文件混入当前包。多个候选无法确定 vanilla 回退归属时跳过接管。

## 配置

首次启动生成 `config/getbackres.properties`，修改后重启：

| 配置 | 默认值 | 用途 |
|---|---|---|
| `enable_legacy_gui_ext` | true | 启用接管 |
| `dry_run` | false | 只识别与记录，保留原 shader |
| `debug_visual` | false | 顶点相位诊断 |
| `verbose` | false | 额外诊断日志 |
| `corner_order` | auto | 自动；legacy/rotated 仅用于排查 |

## 从源码构建

安装 JDK 25，配置 `JAVA_HOME`，然后执行：

```powershell
.\gradlew.bat build
```

Linux/macOS：`chmod +x gradlew` 后执行 `./gradlew build`。首次构建需要联网下载 Gradle 与 Minecraft/Fabric 依赖。产物位于 `build/libs`，带 `-sources` 的 JAR 只用于源码查看，不能放进 mods。

## 署名

原有署名：xbutfly(XB昙)。维护与版本适配：Kyeitk。保留源码和资源中的原有作者声明。
