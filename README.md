# 拾光市集 - 简易二手交易平台

这是一个基于 Servlet + HTML/CSS/Bootstrap + JavaScript + Chart.js 的简易在线二手商城示例。

## 功能

- 商品浏览、详情查看、发布表单
- 发布商品时支持本地图片上传
- MySQL 持久化保存商品、用户、分类、管理员操作日志
- 管理员后台支持登录、软删除、恢复商品、标记已售
- 普通用户支持注册、登录、退出，并在输入用户名时异步检查是否合法或已存在
- Servlet 提供商品增删改查接口
- 支持按关键词、分类、价格区间筛选商品
- Chart.js 分类饼图展示分类占比
- Chart.js 价格直方图展示价格分布
- 双价格滑块实时更新列表和图表
- 点击分类按钮或饼图分类后，高亮对应分类并刷新数据

## 项目结构

```text
src/main/java/com/example/market
  Product.java
  ProductStore.java
  ProductServlet.java

src/main/webapp
  index.html
  detail.html
  publish.html
  css/styles.css
  js/app.js
  WEB-INF/web.xml
```

## 运行方式

1. 安装 Maven、Tomcat 9 和 MySQL。
2. 创建数据库：

```sql
CREATE DATABASE second_hand_market
DEFAULT CHARACTER SET utf8mb4
DEFAULT COLLATE utf8mb4_unicode_ci;
```

3. 根据自己的 MySQL 账号修改 `src/main/webapp/WEB-INF/web.xml` 中的 `db.user`、`db.password`。
   应用启动时会自动创建表、初始化分类和默认管理员。
4. 在项目根目录执行：

```bash
mvn clean package
```

5. 将 `target/second-hand-market.war` 放入 Tomcat 的 `webapps` 目录。
6. 启动 Tomcat，访问：

```text
http://localhost:8080/second-hand-market/
```

管理员后台：

```text
http://localhost:8080/second-hand-market/admin.html
```

默认账号：

```text
admin / admin123
```

## 接口

- `GET /api/products` 查询商品，支持 `keyword`、`category`、`minPrice`、`maxPrice`
- `GET /api/products/{id}` 查询商品详情
- `POST /api/products` 发布商品
- `PUT /api/products/{id}` 修改商品
- `DELETE /api/products/{id}` 删除商品
