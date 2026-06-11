# 黑马云智能平台 (HeiMa AI Portal)

一个基于 Spring AI 和 Vue 3 的智能对话平台，支持多种 AI 场景应用，包括通用聊天、PDF 文档智能分析、客服咨询和哄哄模拟器游戏等。

## 项目介绍

黑马云智能平台是一个现代化的 AI 应用门户，集成了多种 AI 能力，为用户提供丰富的智能交互体验。平台采用前后端分离架构，后端基于 Spring Boot 3.2 + Spring AI，前端基于 Vue 3 + TypeScript 构建。

## 核心功能

### 1. AI 智能聊天 (AI Chat)

- 支持多轮对话功能，基于 Spring AI 的 ChatMemory 机制实现上下文记忆
- 支持图片、音频、视频等多种媒体文件上传
- 流式响应技术，实时显示 AI 回复
- 聊天历史记录管理

#### 重点代码讲解

**ChatClient 配置** ([CommonConfig.java#L50-62](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/config/CommonConfig.java#L50-62))
```java
@Bean
public ChatClient chatClient(OllamaChatModel model, ChatMemory chatMemory){
    return ChatClient
            .builder(model)
            // 设置AI助手的系统提示词，定义了小团团的人格设定
            .defaultSystem("你是一个热心、可爱的智能助手，你的名字叫小团团，请以小团团的身份和语气回答问题。")
            .defaultAdvisors(
                new SimpleLoggerAdvisor(),  // 日志记录，方便调试
                // 关键代码：ChatMemory 实现多轮对话上下文记忆
                // 每次对话都会自动保存到 InMemoryChatMemory 中
                MessageChatMemoryAdvisor.builder(chatMemory).build()
            )
            .build();
}
```

**会话历史管理** ([ChatHistoryController.java#L29-36](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/controller/ChatHistoryController.java#L29-36))
```java
@GetMapping("/{type}/{chatId}")
public List<MessageVO> getChatHistory(@PathVariable("type") String type, @PathVariable("chatId") String chatId){
    // 关键代码：从 ChatMemory 中获取指定会话的所有消息
    // Integer.MAX_VALUE 表示获取全部历史消息
    List<Message> messages = chatMemory.get(chatId, Integer.MAX_VALUE);
    if(messages == null){
        return List.of();
    }
    return messages.stream().map(MessageVO::new).toList();
}
```

---

### 2. PDF 智能助手 (ChatPDF)

- PDF 文件上传与解析
- 基于向量数据库的语义检索（RAG）
- 文档内容智能问答
- PDF 在线预览功能
- 分页导航

#### 重点代码讲解

**PDF 解析配置** ([PdfController.java#L135-148](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/controller/PdfController.java#L135-148))
```java
private void writeToVectorStore(Resource resource) {
    // 1. 创建PDF读取器
    PagePdfDocumentReader reader = new PagePdfDocumentReader(
            resource,
            PdfDocumentReaderConfig.builder()
                    .withPageExtractedTextFormatter(ExtractedTextFormatter.defaults())
                    // 关键代码：每1页PDF作为一个Document
                    // 这样设计的好处是检索时能精确定位到具体某一页的内容
                    .withPagesPerDocument(1)
                    .build()
    );
    // 2. 读取PDF文档，拆分为Document列表
    List<Document> documents = reader.read();
    // 3. 写入向量库用于后续语义检索
    vectorStore.add(documents);
}
```

**向量检索问答配置** ([CommonConfig.java#L95-115](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/config/CommonConfig.java#L95-115))
```java
@Bean
@Primary
public ChatClient PdfChatClient(OpenAiChatModel model, ChatMemory chatMemory, VectorStore vectorStore){
    return ChatClient
            .builder(model)
            // 关键提示词：要求AI基于上下文回答，不要随意编造
            .defaultSystem("请根据上下文回答问题，遇到上下文没有的问题，不要随意编造。")
            .defaultAdvisors(
                    new SimpleLoggerAdvisor(),
                    MessageChatMemoryAdvisor.builder(chatMemory).build(),
                    // 关键代码：RAG核心 - 向量检索问答顾问
                    // similarityThreshold(0.6)：相似度阈值0.6，低于此值的文档不返回
                    // topK(2)：返回最相关的2个文档块
                    new QuestionAnswerAdvisor(
                            vectorStore,
                            SearchRequest.builder()
                                    .similarityThreshold(0.6)
                                    .topK(2)
                                    .build())
            )
            .build();
}
```

**PDF文件本地存储** ([LocalPdfFileRepository.java#L36-65](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/repository/LocalPdfFileRepository.java#L36-65))
```java
@Override
public boolean save(String chatId, Resource resource) {
    // 关键代码：以 chatId 为前缀保存文件
    // 文件命名格式：chatId_originalFilename
    // 例如：pdf_1778227151730_面试.pdf
    String uniqueFilename = chatId + "_" + filename;
    File target = new File(storagePath.toFile(), uniqueFilename);

    try (InputStream is = resource.getInputStream()) {
        Files.copy(is, target.toPath());
    }
    // chatFiles是一个Properties对象，用于存储chatId到文件名的映射
    chatFiles.put(chatId, uniqueFilename);
    return true;
}
```

**向量数据持久化** ([LocalPdfFileRepository.java#L79-105](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/repository/LocalPdfFileRepository.java#L79-105))
```java
@PostConstruct
private void init() {
    // 启动时从 chat-pdf.properties 加载chatId到文件名的映射
    chatFiles.load(new BufferedReader(...));
    // 启动时从 chat-pdf.json 加载向量数据到VectorStore
    SimpleVectorStore simpleVectorStore = (SimpleVectorStore) vectorStore;
    simpleVectorStore.load(vectorResource);
}

@PreDestroy
private void persistent() {
    // 应用关闭时持久化chatId映射到 chat-pdf.properties
    chatFiles.store(new FileWriter("chat-pdf.properties"), ...);
    // 应用关闭时持久化向量数据到 chat-pdf.json
    SimpleVectorStore simpleVectorStore = (SimpleVectorStore) vectorStore;
    simpleVectorStore.save(new File("chat-pdf.json"));
}
```

---

### 3. 智能客服 (Customer Service)

- 黑马程序员智能客服"小黑"
- 课程咨询与预约功能
- 自动预约信息生成
- 智能对话引导

#### 重点代码讲解

**客服系统提示词** ([SystemConstants.java#L68-104](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/constants/SystemConstants.java#L68-104))
```java
public static final String SERVICE_SYSTEM_PROMPT = """
    【系统角色与身份】
    你是一家名为"黑马程序员"的职业教育公司的智能客服，你的名字叫"小黑"。
    // ... 其他规则 ...

    【课程咨询规则】
    1. 在提供课程建议前，先和用户打个温馨的招呼，然后温柔地确认并获取以下关键信息：
       - 学习兴趣（对应课程类型）
       - 学员学历
    2. 获取信息后，通过工具queryCourse查询符合条件的课程
    3. 切记不能直接告诉用户课程价格
    // ...

    【课程预约规则】
    1. 在帮助用户预约课程前，先温柔地询问用户希望在哪个校区进行试听
    2. 预约前必须收集：用户姓名、联系方式、备注
    3. 调用工具createCourseReservation生成预约单
    """;
```

**客服ChatClient配置** ([CommonConfig.java#L79-93](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/config/CommonConfig.java#L79-93))
```java
@Bean
public ChatClient ServiceChatClient(OpenAiChatModel model, ChatMemory chatMemory, CourseTools courseTools){
    return ChatClient
            .builder(model)
            .defaultSystem(SystemConstants.SERVICE_SYSTEM_PROMPT)
            .defaultAdvisors(
                    new SimpleLoggerAdvisor(),
                    MessageChatMemoryAdvisor.builder(chatMemory).build()
            )
            // 关键代码：为客服配置工具集
            // AI可以根据对话内容自动调用这些工具
            .defaultTools(courseTools)
            .build();
}
```

**客服工具类** ([CourseTools.java](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/tools/CourseTools.java))
```java
@Component
public class CourseTools {
    // 根据条件查询课程
    @Tool(description = "根据条件查询课程")
    public List<Course> queryCourse(@ToolParam(description = "查询的条件") CourseQuery courseQuery) {
        // 使用MyBatis-Plus构建动态查询
        QueryChainWrapper<Course> wrapper = courseService.query()
                .eq(courseQuery.getType() != null, "Type", courseQuery.getType())
                .le(courseQuery.getEdu() != null, "Edu", courseQuery.getEdu());
        return wrapper.list();
    }

    // 查询所有校区
    @Tool(description = "查询所有校区")
    public List<School> querySchool() {
        return schoolService.list();
    }

    // 生成课程预约单 - 关键功能
    @Tool(description = "生成预约单，返回预约单号")
    public Integer createCourseReservation(
            @ToolParam(description = "预约课程") String course,
            @ToolParam(description = "预约校区") String school,
            @ToolParam(description = "学生姓名") String studentName,
            @ToolParam(description = "联系电话") String contactInfo,
            @ToolParam(description = "备注", required = false) String remark) {
        // 创建预约记录并保存到数据库
        CourseReservation courseReservation = new CourseReservation();
        courseReservation.setCourse(course);
        courseReservation.setSchool(school);
        courseReservation.setStudentName(studentName);
        courseReservation.setContactInfo(contactInfo);
        courseReservation.setRemark(remark);
        courseReservationService.save(courseReservation);
        // 返回预约单号
        return courseReservation.getId();
    }
}
```

---

### 4. 哄哄模拟器 (Comfort Simulator)

- AI 驱动的互动游戏
- 实时原谅值进度条
- 对话轮次限制机制
- 游戏结果评估

#### 重点代码讲解

**游戏系统提示词** ([SystemConstants.java#L4-66](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/constants/SystemConstants.java#L4-66))
```java
public static final String GAME_SYSTEM_PROMPT = """
    你需要根据以下任务中的描述进行角色扮演，你只能以女友身份回答

    ## Goal
    你扮演用户女友的角色。现在你很生气，用户需要尽可能的说正确的话来哄你开心。

    ## Rules
    // 关键规则：
    - 初始原谅值为 20
    - 每次交互会增加或者减少原谅值
    - 原谅值达到 100：游戏通关
    - 原谅值为 0：游戏失败

    // 原谅值等级：
    - -10 为非常生气
    - -5 为生气
    - 0 为正常
    - +5 为开心
    - +10 为非常开心

    ## Output format
    {女友心情}{女友说的话}
    得分：{+-原谅值增减}
    原谅值：{当前原谅值}/100
    """;
```

**游戏ChatClient配置** ([CommonConfig.java#L64-77](file:///d:/repo/spring-ai-protal-master/backend/heima-ai/src/main/java/com/jiang/config/CommonConfig.java#L64-77))
```java
@Bean
public ChatClient gameChatClient(OpenAiChatModel model, ChatMemory chatMemory){
    return ChatClient
            .builder(model)
            // 加载哄哄模拟器的游戏规则系统提示词
            .defaultSystem(SystemConstants.GAME_SYSTEM_PROMPT)
            .defaultAdvisors(
                    new SimpleLoggerAdvisor(),
                    MessageChatMemoryAdvisor.builder(chatMemory).build()
            )
            .build();
}
```

**游戏轮次控制** ([frontend/src/views/GameChat.vue](file:///d:/repo/spring-ai-protal-master/frontend/src/views/GameChat.vue))
```javascript
const MAX_ROUNDS = 10  // 最大对话轮次
const currentRound = ref(0)

// 检查游戏是否结束
if (currentRound.value >= MAX_ROUNDS) {
    isGameOver.value = true
    if (forgiveness.value >= 100) {
        gameResult.value = '恭喜你！在最后一轮成功哄好了女友！💕'
    } else {
        gameResult.value = `游戏结束：对话轮次已达上限(${MAX_ROUNDS}轮)，当前原谅值为${forgiveness.value}`
    }
}

// 从AI回复中提取原谅值
const forgivenessMatch = accumulatedContent.match(/原谅值[:：]\s*(\d+)/i)
if (forgivenessMatch) {
    const newForgiveness = parseInt(forgivenessMatch[1])
    forgiveness.value = Math.min(100, Math.max(0, newForgiveness))
}
```

---

## 技术架构

### 后端技术栈
- **框架**: Spring Boot 3.2.0
- **AI 框架**: Spring AI 1.0.0-M6
- **数据库**: MySQL 8.0
- **ORM**: MyBatis-Plus 3.5.7
- **向量数据库**: Spring AI VectorStore (支持 Ollama/OpenAI)
- **异步处理**: Spring @Async
- **文件存储**: 本地文件系统

### 前端技术栈
- **框架**: Vue 3.4 + TypeScript
- **构建工具**: Vite 6
- **UI 组件**: Naive UI
- **状态管理**: Pinia 3
- **路由**: Vue Router 4
- **Markdown 渲染**: marked + DOMPurify
- **PDF 预览**: @pdftron/webviewer
- **工具库**: VueUse

### AI 模型支持
- **Ollama**: 支持 DeepSeek-R1:8B 等本地模型
- **OpenAI Compatible API**: 支持阿里云通义千问 (Qwen-Max-Latest)
- **Embedding**: text-embedding-v4 (1024 维)

## 项目结构

```
spring-ai-protal-master/
├── backend/                    # 后端项目
│   └── heima-ai/
│       ├── src/main/java/com/jiang/
│       │   ├── config/        # 配置类
│       │   │   ├── CommonConfig.java     # 核心配置：ChatClient、VectorStore等Bean
│       │   │   ├── GlobalExceptionHandler.java
│       │   │   └── MvcConfig.java
│       │   ├── controller/    # 控制器层
│       │   │   ├── ChatController.java      # AI聊天
│       │   │   ├── ChatHistoryController.java # 会话历史
│       │   │   ├── CustomerServiceController.java # 客服
│       │   │   ├── GameController.java      # 哄哄模拟器
│       │   │   └── PdfController.java      # PDF助手
│       │   ├── entity/        # 数据实体
│       │   │   ├── po/       # 持久化对象
│       │   │   ├── query/    # 查询对象
│       │   │   └── vo/       # 视图对象
│       │   ├── mapper/        # MyBatis 映射层
│       │   ├── repository/    # 数据仓储层
│       │   │   ├── ChatHistoryRepository.java     # 会话历史仓储
│       │   │   ├── FileRepository.java           # 文件仓储接口
│       │   │   └── LocalPdfFileRepository.java   # PDF本地存储实现
│       │   ├── service/       # 业务逻辑层
│       │   ├── tools/        # AI工具类
│       │   │   └── CourseTools.java   # 客服工具：查课程、查校区、预约
│       │   └── constants/     # 常量
│       │       └── SystemConstants.java  # 系统提示词常量
│       └── src/main/resources/
│           └── application.yaml
├── frontend/                  # 前端项目
│   └── src/
│       ├── components/       # 公共组件
│       ├── views/            # 页面视图
│       │   ├── AIChat.vue         # AI聊天页面
│       │   ├── ChatPDF.vue        # PDF助手页面
│       │   ├── CustomerService.vue # 客服页面
│       │   └── GameChat.vue       # 哄哄模拟器页面
│       ├── services/         # API服务
│       ├── stores/           # 状态管理
│       └── router/           # 路由配置
├── pdf-storage/              # PDF文件存储目录
└── README.md
```

## 环境要求

### 后端环境
- JDK 17+
- Maven 3.8+
- MySQL 8.0+
- Ollama (可选，用于本地模型)
- 阿里云 DashScope API Key (用于通义千问)

### 前端环境
- Node.js 18+
- npm 9+

## 快速开始

### 1. 克隆项目
```bash
git clone <repository-url>
cd spring-ai-protal-master
```

### 2. 配置后端

编辑 `backend/heima-ai/src/main/resources/application.yaml`:

```yaml
spring:
  ai:
    ollama:
      base-url: http://localhost:11434  # Ollama 地址
      chat:
        model: deepseek-r1:8b          # 使用的模型
    openai:
      base-url: https://dashscope.aliyuncs.com/compatible-mode
      api-key: ${OPENAI_API_KEY}       # 设置你的 API Key
  datasource:
    url: jdbc:mysql://localhost:3306/itheima
    username: root
    password: 123456
```

### 3. 初始化数据库
```sql
CREATE DATABASE IF NOT EXISTS itheima DEFAULT CHARACTER SET utf8mb4;
```

### 4. 启动后端
```bash
cd backend/heima-ai
./mvnw spring-boot:run
```

### 5. 启动前端
```bash
cd frontend
npm install
npm run dev
```

### 6. 访问应用
打开浏览器访问 `http://localhost:5173`

## API 接口

### AI 聊天
- `POST /ai/chat` - 通用对话
- `GET /ai/history/{type}` - 获取聊天历史会话列表
- `GET /ai/history/{type}/{chatId}` - 获取指定会话的所有消息

### PDF 功能
- `POST /ai/pdf/upload/{chatId}` - 上传 PDF 文件
- `GET /ai/pdf/file/{chatId}` - 下载 PDF 文件
- `POST /ai/pdf/chat` - PDF 内容问答

### 客服功能
- `POST /ai/service` - 客服对话

### 游戏功能
- `POST /ai/game` - 哄哄模拟器对话

## 解决的问题

### 1. 教育行业痛点
- **资料检索效率低**: 学生需要在大段 PDF 文档中查找信息，通过 ChatPDF 功能可以直接提问获取答案
- **客服压力大**: 常见问题由 AI 客服处理，释放人工客服处理更复杂的问题
- **学习互动性差**: 哄哄模拟器提供趣味性的 AI 互动体验

### 2. 技术实现亮点
- **流式响应**: 使用 Server-Sent Events (SSE) 实现打字机效果的实时回复
- **向量检索**: 利用 Embedding 技术实现语义级别的文档检索（RAG）
- **会话管理**: 完善的多会话管理和历史记录功能
- **异步处理**: PDF 文件上传和向量存储异步执行，不阻塞主流程

### 3. 多模型支持
- 支持本地部署的 Ollama 模型，降低使用成本
- 支持阿里云通义千问等云端模型，保证回复质量
- 向量存储支持多种后端，灵活适配不同部署环境

## 配置说明

### Ollama 本地模型配置
```bash
# 安装 Ollama
curl -fsSL https://ollama.com/install.sh | sh

# 拉取模型
ollama pull deepseek-r1:8b

# 验证运行
ollama list
```

### 环境变量
| 变量名 | 说明 | 示例 |
|--------|------|------|
| OPENAI_API_KEY | 阿里云 DashScope API Key | sk-xxxxxxxx |

## 开发指南

### 添加新的 AI 功能
1. 在 `controller` 包下创建新的 Controller
2. 在 `service` 包下实现业务逻辑
3. 在 `config` 包下配置新的 ChatClient Bean
4. 在前端 `views` 下创建对应的页面组件

### 数据库操作
项目使用 MyBatis-Plus，实体类放在 `entity/po` 包下：
```java
@Data
@TableName("course")
public class Course {
    private Long id;
    private String name;
    private String description;
}
```

## 许可证

本项目仅供学习交流使用。

## 联系方式

如有问题，请提交 Issue 或联系开发团队。
