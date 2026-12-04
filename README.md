# WitherStorm-Legacy-For-GC2

上游资源已整合到 `src/main/resources/upstream`。游戏运行需要末世之乐（Farmer's Future Delight）1.6.1 或更新版本。

```powershell
# 在本项目的同级目录获取末世之乐；保留此目录名以匹配 Maven 坐标。
git clone https://github.com/xy177/Farmers-Future-Delight.git ../Farmers-Future-Delight
git -C ../Farmers-Future-Delight checkout 2a3d890d7984f0ccbc20682a0f083c000e56d1b6

# 末世之乐的 ForgeGradle 构建使用 JDK 8，将运行 JAR 发布到本地 Maven。
Set-Location ../Farmers-Future-Delight
./gradlew.bat publishToMavenLocal

# 本项目使用 JDK 25；切换 JAVA_HOME 后编译和运行测试。
Set-Location ../CrackersWitherStormLegacy
./gradlew.bat build
```
