# 哦鲸鲸

一个 Android 上的第三方 LLM 聊天客户端。用自己申请的 API Key，接哪家都行，和任何官方 App 都没有关系。

<img src="https://raw.githubusercontent.com/Tricolor-XH/Ohwhale_ale/main/docs/home.jpg" width="280">

平时我拿它当 DeepSeek 的主力客户端用。流式输出、思考过程折叠、联网搜索这些都有。提问可以改，回答可以重新生成，几次回答之间能来回切换，旧的那条不会丢。

<img src="https://raw.githubusercontent.com/Tricolor-XH/Ohwhale_ale/main/docs/chat.jpg" width="280">

外观上花的时间比功能还多。两套皮肤，一套克制的蓝白，一套大圆角配渐变标题，都做了暗色版。背景是缓慢流动的极光，觉得晃眼可以在设置里关掉。

服务商不止 DeepSeek。硅基流动、火山方舟、OpenRouter、本地 Ollama 都内置了，也能自己加。每个服务商单独存端点和 Key，来回切不会互相覆盖。地址填好点一下，就能把它支持的模型列表拉下来。

花了多少钱也看得见。余额、token 用量、缓存命中率、峰谷价，都在界面里。

<img src="https://raw.githubusercontent.com/Tricolor-XH/Ohwhale_ale/main/docs/balance.jpg" width="280">

## 编译

JDK 17 加 Android SDK 35，`./gradlew assembleRelease`，产物在 `app/build/outputs/apk/release`。

没有配签名会自动用 debug 签名，装上去一样能跑。要打正式包，就在 `local.properties` 里补上 keystore 的路径和口令。

下载 Gradle 卡住的话，把 `gradle-wrapper.properties` 里的地址换成腾讯云的镜像。

## 关于数据

API Key 和聊天记录都只存在本机。没有统计，没有埋点，没有接任何第三方 SDK。只有发消息和传附件的时候，内容才会发到你配置的那个服务端点。

## 协议

MIT。保留版权声明就行。

Copyright (c) 2026 Tricolor
