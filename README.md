## 定制打包说明

### 配置项说明

|配置项|必填|说明|
|-|-|-|
|`defaultUrl`|**是**|内置默认配置地址，支持单仓或多仓 JSON|
|`keyAlias`|否|签名密钥别名|
|`storeFile`|否|签名密钥文件路径|
|`storePassword`|否|签名密钥密码|

### 配置示例

```properties
# 内置线路地址
defaultUrl=https://example.com/vod.json

# Release 签名配置
keyAlias=your_alias
storeFile=/path/to/release.jks
storePassword=your_password
```

### 常用打包命令

```powershell
# TV 端
.\gradlew.bat :app:assembleLeanbackRelease
.\gradlew.bat :app:assembleLeanbackDebug

# 手机端
.\gradlew.bat :app:assembleMobileRelease
.\gradlew.bat :app:assembleMobileDebug
```

> 若项目路径包含中文等非 ASCII 字符，请附加参数 `"-Pandroid.overridePathCheck=true"`

