package edu.course.minispring.internal.scan;

import edu.course.minispring.annotation.Component;
import edu.course.minispring.api.ScopeType;
import edu.course.minispring.exception.ErrorCode;
import edu.course.minispring.exception.MiniSpringException;
import edu.course.minispring.internal.beans.BeanDefinition;
import edu.course.minispring.internal.beans.BeanDefinitionRegistry;
import java.io.File;
import java.io.IOException;
import java.lang.reflect.Modifier;
import java.net.URISyntaxException;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Stream;

/**
 * 限定范围的 {@code @Component} 扫描器：只发现定义并登记到现有
 * {@link BeanDefinitionRegistry}，不创建对象、不执行生命周期回调、不生成代理。
 *
 * <p>它在 MiniSpring 中只承担“发现 + 登记”两件事。注册完成后，对象的创建、构造器依赖注入、
 * 作用域、生命周期回调和 AOP 代理仍然由 {@code DefaultBeanFactory}、B 的 Scope/Lifecycle、
 * C 的 ProxyFactory 等原有组件按完全相同的流程完成。扫描器本身不持有这些组件。</p>
 *
 * <h2>一次 {@link #scan(String)} 的完整流程</h2>
 * <ol>
 *   <li>校验包名是否为空、是否是合法的 Java 包名；</li>
 *   <li>确定类加载器：优先线程上下文类加载器，否则使用本类自己的类加载器；</li>
 *   <li>把包名 {@code edu.course.demo} 转成资源路径 {@code edu/course/demo}，
 *       通过 {@code ClassLoader.getResources(...)} 找到对应的普通编译输出目录；</li>
 *   <li>只保留 {@code file:} 协议的目录，{@code jar:} 等协议跳过；</li>
 *   <li>对每个目录用 {@code Files.walk} 递归遍历所有 {@code .class} 文件；</li>
 *   <li>根据文件相对路径拼接出完整类名，用 {@code Class.forName(..., false, loader)} 加载；</li>
 *   <li>过滤掉非具体类，以及没有在类上<b>直接</b>标注 {@code @Component} 的类；</li>
 *   <li>把类简单名首字母小写生成 Bean 名称，构造
 *       {@code new BeanDefinition(name, type, ScopeType.SINGLETON)}；</li>
 *   <li>调用 {@link BeanDefinitionRegistry#register(BeanDefinition)} 登记定义，
 *       重名等规则完全复用现有注册表校验。</li>
 * </ol>
 *
 * <h2>目录与类名推导示例</h2>
 * <pre>
 * basePackage = "edu.course.demo"
 * packagePath = "edu/course/demo"
 * 类加载器返回的目录 = /project/demo/target/classes/edu/course/demo
 * 遍历到的文件       = /project/demo/target/classes/edu/course/demo/sub/SubComponent.class
 * relative           = sub/SubComponent.class
 * className          = edu.course.demo.sub.SubComponent
 * beanName           = subComponent（默认 SINGLETON）
 * </pre>
 *
 * <h2>为什么只扫描 {@code file:} 目录</h2>
 * <p>任务书 §3.2 明确只要求扫描普通编译输出目录中的 {@code .class} 文件，不要求扫描 JAR、
 * 模块路径、自定义类加载器或复杂依赖包。因此这里只处理 {@code file:} URL，遇到
 * {@code jar:} 等协议直接跳过，保证实现简单、行为可预测。</p>
 *
 * <h2>线程与状态约定</h2>
 * <p>本扫描器没有可变实例字段（只有构造时注入的 final registry），单次 {@code scan} 内的
 * 临时状态都保存在局部变量里；它只应在容器处于 {@code NEW} 状态时被调用（由
 * {@code MiniApplicationContext.scan} 负责状态检查），且不承诺多线程同时扫描同一个注册表。</p>
 */
public final class ComponentScanner {
    /**
     * 扫描结果统一交给现有注册表保存；扫描器只“写定义”，不保存对象实例。
     * 通过构造器注入，避免扫描器自己 new 一个注册表而绕开容器的共享注册表。
     */
    private final BeanDefinitionRegistry registry;

    /**
     * @param registry 容器现有的 BeanDefinition 注册表；不能为 null
     */
    public ComponentScanner(BeanDefinitionRegistry registry) {
        this.registry = Objects.requireNonNull(registry, "registry");
    }

    /**
     * 递归扫描指定包及其子包中直接标注 {@link Component} 的具体类，并以默认单例作用域注册。
     *
     * <p>示例：{@code scan("edu.course.demo")} 会扫描该包目录及其所有子目录中的
     * {@code .class} 文件，但只处理类上直接标了 {@code @Component} 的具体类。</p>
     *
     * <p>本方法只登记 {@code BeanDefinition}，不会实例化任何对象，也不会执行
     * {@code @Init}、{@code @Destroy} 或生成 JDK 代理。</p>
     *
     * @param basePackage 要扫描的包名，例如 {@code edu.course.demo}
     * @throws MiniSpringException 包名非法、找不到普通目录或类加载失败时，
     *                             错误码为 {@code INVALID_BEAN_DEFINITION}；
     *                             重名时由注册表抛 {@code DUPLICATE_BEAN}
     */
    public void scan(String basePackage) {
        // 1. 校验包名：null、空白、含空段/非法字符都直接拒绝，避免后面拼出奇怪的资源路径。
        String packageName = validatePackage(basePackage);

        // 2. 选择用于加载目标类的类加载器。
        ClassLoader classLoader = resolveClassLoader();

        // 3. 包名转目录形式的资源路径：edu.course.demo → edu/course/demo
        String packagePath = packageName.replace('.', '/');

        // 4. 找到这个包在普通编译输出目录中的物理位置；JAR 等非 file: 资源会被忽略。
        Set<Path> roots = findClasspathDirectories(packageName, packagePath, classLoader);
        if (roots.isEmpty()) {
            // 任务书不要求扫描 JAR；如果 classpath 上没有任何 file: 目录能对应这个包，
            // 这里明确报错，而不是悄悄当作“什么都没扫到”。
            throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                    "No classpath directory found for package: " + packageName);
        }

        // 5. 同一个类可能被多个 classpath 目录同时提供（例如重复的构建输出目录），
        // 记录已经处理过的完整类名，避免同一个类被重复登记。
        Set<String> visitedClassNames = new HashSet<>();

        // 6. 逐个目录递归扫描；扫描顺序由目录内 .class 路径排序保证确定性。
        for (Path root : roots) {
            scanDirectory(root, packageName, classLoader, visitedClassNames);
        }
    }

    /**
     * 校验扫描包名：不能为空，且每个用点分隔的段都必须是合法的 Java 标识符片段。
     *
     * <p>例如 {@code edu.course.demo} 合法；{@code ""}、{@code ".demo"}、
     * {@code "edu..demo"}、{@code "edu.1demo"} 都不合法。</p>
     *
     * @return 去掉首尾空白后的包名
     */
    private static String validatePackage(String basePackage) {
        if (basePackage == null || basePackage.isBlank()) {
            throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                    "Scan base package must not be blank");
        }
        String trimmed = basePackage.trim();
        // 使用 -1 保留末尾的空段，例如 "edu.demo." 会得到 ["edu", "demo", ""]，从而被拒绝。
        String[] segments = trimmed.split("\\.", -1);
        for (String segment : segments) {
            if (segment.isEmpty() || !isJavaIdentifier(segment)) {
                throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                        "Invalid scan base package: " + basePackage);
            }
        }
        return trimmed;
    }

    /**
     * 判断一个字符串是否可以作为 Java 标识符（用于校验包名中的单个段）。
     * 第一字符必须是 Java 标识符起始字符，其余字符必须是 Java 标识符组成部分。
     */
    private static boolean isJavaIdentifier(String segment) {
        if (!Character.isJavaIdentifierStart(segment.charAt(0))) {
            return false;
        }
        for (int i = 1; i < segment.length(); i++) {
            if (!Character.isJavaIdentifierPart(segment.charAt(i))) {
                return false;
            }
        }
        return true;
    }

    /**
     * 选择加载扫描目标类所用的类加载器。
     *
     * <p>优先使用线程上下文类加载器（测试框架、应用容器通常会设置它，能同时看到
     * {@code target/classes} 和 {@code target/test-classes}）；如果为空，再退回本类所在的
     * 类加载器。</p>
     */
    private static ClassLoader resolveClassLoader() {
        ClassLoader contextClassLoader = Thread.currentThread().getContextClassLoader();
        return contextClassLoader != null ? contextClassLoader : ComponentScanner.class.getClassLoader();
    }

    /**
     * 通过类加载器定位包名对应的普通文件目录（只接受 {@code file:} 协议）。
     *
     * <p>例如 {@code packageName = "edu.course.demo"} 时，
     * {@code packagePath = "edu/course/demo"}；类加载器会返回 classpath 中所有匹配该路径的
     * URL。普通 Maven 构建输出是 {@code file:/.../target/classes/edu/course/demo}，
     * 这里转换为 {@link Path} 并确认它是目录。{@code jar:file:/...!/edu/course/demo}
     * 等协议直接跳过（任务书不要求 JAR 扫描）。</p>
     *
     * @param packageName 原始包名，仅用于错误信息
     * @param packagePath 用斜杠分隔的资源路径
     * @param classLoader 用于查找资源的类加载器
     * @return 所有匹配的普通目录（保持发现顺序、去重）
     */
    private static Set<Path> findClasspathDirectories(String packageName, String packagePath,
            ClassLoader classLoader) {
        Set<Path> roots = new LinkedHashSet<>();
        try {
            Enumeration<URL> resources = classLoader.getResources(packagePath);
            while (resources.hasMoreElements()) {
                URL url = resources.nextElement();
                if (!"file".equalsIgnoreCase(url.getProtocol())) {
                    // JAR、jrt 等非普通目录协议不在本选做支持范围内。
                    continue;
                }
                try {
                    // URL 需要先转 URI；URI 再转 Path，避免路径中的转义字符（如空格）出问题。
                    Path directory = Paths.get(url.toURI());
                    if (Files.isDirectory(directory)) {
                        roots.add(directory);
                    }
                } catch (URISyntaxException ex) {
                    throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                            "Invalid classpath directory for package " + packageName + ": " + url, ex);
                }
            }
        } catch (IOException ex) {
            throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                    "Failed to locate package in classpath: " + packageName, ex);
        }
        return roots;
    }

    /**
     * 递归扫描一个物理目录下的所有 {@code .class} 文件，并逐个判断是否需要登记。
     *
     * <p>处理顺序按文件路径字符串排序，保证多次运行时注册（以及可能的重复名称报错）顺序稳定。
     * 某个文件加载失败会包装成 {@code INVALID_BEAN_DEFINITION} 抛出。</p>
     *
     * @param root              该包的物理目录（已经对应 {@code basePackage}）
     * @param basePackage       当前扫描的根包名
     * @param classLoader       加载类使用的类加载器
     * @param visitedClassNames 跨多个目录根去重用，避免同一个类被重复登记
     */
    private void scanDirectory(Path root, String basePackage, ClassLoader classLoader,
            Set<String> visitedClassNames) {
        List<Path> classFiles;
        try (Stream<Path> paths = Files.walk(root)) {
            // Files.walk 深度优先遍历 root 本身及所有子目录，因此能递归子包。
            classFiles = paths.filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().endsWith(".class"))
                    .sorted(Comparator.comparing(path -> path.toString()))
                    .toList();
        } catch (IOException ex) {
            throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                    "Failed to scan classpath directory: " + root, ex);
        }

        for (Path classFile : classFiles) {
            String fileName = classFile.getFileName().toString();
            // module-info/package-info 不能作为普通 Bean，也不一定可以用 Class.forName 正常加载。
            if (fileName.equals("module-info.class") || fileName.equals("package-info.class")) {
                continue;
            }

            // 由相对路径推导完整类名：
            //   sub/SubComponent.class → (去掉 .class) sub/SubComponent → 点号替换 → sub.SubComponent
            //   再拼上 basePackage → edu.course.demo.sub.SubComponent
            String relative = root.relativize(classFile).toString();
            String className = basePackage + "."
                    + relative.substring(0, relative.length() - ".class".length())
                            .replace(File.separatorChar, '.');

            // 同一个类名可能来自多个 classpath 根（正常 Maven 构建一般不会），只处理一次。
            if (!visitedClassNames.add(className)) {
                continue;
            }

            // 只加载类元数据，不执行静态初始化块（initialize=false）。
            Class<?> type = loadClass(className, classLoader);

            // 只接受：具体可实例化类 + 类上直接标注 @Component。
            // 注意：Component 没有 @Inherited，也没有组合注解处理，因此子类/元注解不会被识别。
            if (!isScannableConcreteClass(type) || !type.isAnnotationPresent(Component.class)) {
                continue;
            }

            // 默认以 singleton 作用域登记；名称由类简单名首字母小写得到。
            // 重名（扫描内部重复或与显式 register 冲突）由 DefaultBeanDefinitionRegistry 统一抛
            // DUPLICATE_BEAN；构造器数量/类型校验也由同一个注册表负责，扫描器不重复实现。
            registry.register(new BeanDefinition(beanName(type), type, ScopeType.SINGLETON));
        }
    }

    /**
     * 使用指定类加载器加载扫描到的类。
     *
     * <p>第二个参数传 {@code false} 表示只加载类定义、不执行静态初始化，避免扫描阶段产生
     * 业务副作用。类不存在或依赖缺失（LinkageError）时包装成框架异常，提示是哪个类加载失败。</p>
     */
    private static Class<?> loadClass(String className, ClassLoader classLoader) {
        try {
            return Class.forName(className, false, classLoader);
        } catch (ClassNotFoundException | LinkageError ex) {
            throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                    "Failed to load class while scanning: " + className, ex);
        }
    }

    /**
     * 判断类是否是“具体可实例化类”，用作扫描候选的第一道过滤。
     *
     * <p>排除规则：</p>
     * <ul>
     *   <li>接口、注解、枚举、数组、基本类型；</li>
     *   <li>抽象类（不能直接 new）；</li>
     *   <li>匿名类和局部类（没有稳定可用的简单类名，也不适合作为独立 Bean）；</li>
     *   <li>非静态内部类（构造时需要外围对象，不能独立作为 Bean 创建）。</li>
     * </ul>
     * <p>静态内部类是允许的；构造器数量和 public 可见性仍交由现有注册表校验。</p>
     */
    private static boolean isScannableConcreteClass(Class<?> type) {
        int modifiers = type.getModifiers();
        if (type.isInterface() || type.isAnnotation() || type.isEnum()
                || type.isArray() || type.isPrimitive() || Modifier.isAbstract(modifiers)) {
            return false;
        }
        if (type.isAnonymousClass() || type.isLocalClass()) {
            return false;
        }
        // 成员类中只有 static 的才不依赖外围实例；顶层类 isMemberClass() 为 false，直接通过。
        return !type.isMemberClass() || Modifier.isStatic(modifiers);
    }

    /**
     * 由类简单名生成默认 Bean 名称：首字母转小写，其余保持不变。
     *
     * <p>例如 {@code VenueStore → venueStore}、{@code GreetingConsumer → greetingConsumer}、
     * {@code SubComponent → subComponent}。若简单名为空（理论上已被匿名/局部类过滤掉），
     * 明确报定义错误。</p>
     */
    private static String beanName(Class<?> type) {
        String simpleName = type.getSimpleName();
        if (simpleName.isEmpty()) {
            throw new MiniSpringException(ErrorCode.INVALID_BEAN_DEFINITION,
                    "Cannot derive bean name for " + type.getName());
        }
        return Character.toLowerCase(simpleName.charAt(0)) + simpleName.substring(1);
    }
}
