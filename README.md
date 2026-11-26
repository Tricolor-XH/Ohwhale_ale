# 哦鲸鲸（Whale Chat）

一个 Android 原生的第三方 LLM 聊天客户端。填入自己的 API Key 就能用，不依赖任何官方 App。

> 与 DeepSeek 官方无关。内容由你配置的模型服务生成。

## 功能

**对话**
- 流式输出、深度思考过程折叠展示
- 思考强度 6 档，自动按服务商映射参数（DeepSeek / Qwen3.8 / OpenRouter / 百炼 / OpenAI）
- 联网搜索三路可选：DeepSeek 原生服务端工具、AnySearch、Tavily
- 附件：图片、PDF、DOCX、纯文本（本地解析，不上传原文件）
- 消息树：编辑提问、重新生成、`‹ 2/3 ›` 切换分支、停止后继续生成
- 长按选中文字复制，支持跨段落

**多服务商**
- 内置 DeepSeek / 硅基流动 / 火山方舟 / OpenRouter / Ollama
- 无限自定义服务商，每个独立保存端点、Key、模型列表，可改名
- 一键从服务商 `/models` 拉取可用模型
- 备用通道：主通道 429/402/401 或断网时自动接管

**外观**
- 两套皮肤：DeepSeek 鲸鱼风（克制的蓝白）、Gemini 风（大圆角 + 渐变标题）
- 深浅色：跟随系统 / 始终浅色 / 始终深色，各主题都有独立的暗色配色
- 背景极光动效：首页一团柔和光晕，进入对话后多色缓慢流动，可在设置里关闭

**其他**
- 余额面板（DeepSeek 官方端点）、token 用量与费用统计（含缓存命中率、峰谷价）
- 请求预览：能看到最近一次真实发出的请求体，Key 已脱敏
- 会话历史本地持久化

## 构建

需要 JDK 17+ 和 Android SDK 35。

```bash
# 1. 指向本机 SDK
echo "sdk.dir=/path/to/android-sdk" > local.properties

# 2. 构建
./gradlew assembleRelease
```

产物在 `app/build/outputs/apk/release/`。

没有配置签名时自动用 debug 签名，可以直接装上试。要打正式包就在 `local.properties` 里补上：

```properties
WHALE_STORE_FILE=../keystore/your.jks
WHALE_STORE_PASSWORD=******
WHALE_KEY_ALIAS=******
WHALE_KEY_PASSWORD=******
```

`local.properties` 和 `keystore/` 已在 `.gitignore` 里，不会被提交。

> 国内网络首次跑 `./gradlew` 可能卡在下载 Gradle 上，把
> `gradle/wrapper/gradle-wrapper.properties` 里的 `distributionUrl` 换成
> `https://mirrors.cloud.tencent.com/gradle/gradle-8.11.1-bin.zip` 即可。

跑测试：

```bash
./gradlew testDebugUnitTest
```

## 数据与隐私

- API Key、设置存在本机 `SharedPreferences`，会话存在应用私有目录，都不上传
- 只有发送对话、上传附件、调用语音/搜索时，相应内容才会提交给你配置的服务端点
- 没有统计、没有埋点、没有第三方 SDK

## 协议

MIT，保留版权声明与许可声明即可，详见 [LICENSE](LICENSE)。

```
Copyright (c) 2026 Tricolor
```

## 致谢

流式解析与消息分支的设计参考了 [deepseek-ai/chat-demo](https://github.com/deepseek-ai/chat-demo)（MIT）。
