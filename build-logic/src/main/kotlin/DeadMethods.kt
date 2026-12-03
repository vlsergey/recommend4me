import java.io.File
import java.util.jar.JarFile
import org.objectweb.asm.AnnotationVisitor
import org.objectweb.asm.ClassReader
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.Handle
import org.objectweb.asm.MethodVisitor
import org.objectweb.asm.Opcodes

/** A method of the application's classes: its class, name, descriptor and generic signature, and what it is. */
private class Declared(
    val owner: String,
    val name: String,
    val desc: String,
    val signature: String?,
    val access: Int,
    val annotated: Boolean,
)

/** A class read: its supertypes, its access (whether it is an enum), and whether it is kept as JSON (StoredAsJson). */
private class Read(val superName: String?, val interfaces: List<String>, val access: Int, val json: Boolean)

/**
 * THE METHODS NO CODE CALLS (owner, 2026-12-03: "a check of the dead code in the chain of the CI"), of the compiled
 * classes of the application and of its tests: every class of the application's packages read by ASM, every method it calls, every handle
 * it hands (a lambda, a method reference) and every handle a constant names gathered — by name and descriptor, whatever
 * class names it, so a method called through a subclass or an interface is called. A method none of them names is dead,
 * but one the frameworks call of their own:
 * - one with an annotation the virtual machine keeps (a bean, a listener of events, a handler of requests, a test's
 *   step);
 * - one that overrides or implements a method of a supertype — the application's, a library's or the JDK's: what the
 *   supertype's callers call (a controller of the API's interface, a listener of Spring, `close`, `toString`);
 * - a constructor, a static initializer, a synthetic method or a bridge, one of a name of Kotlin's own (a lambda: `$` in
 *   its name), an enum's own (`values`, `valueOf`, `getEntries`), a `main`;
 * - an accessor of a class the application keeps as JSON (`StoredAsJson`), or of one of the types of its properties,
 *   [storedAsJson]: what Jackson reads as it writes the JSON (owner, 2026-12-03: "for the JSON going out the reading").
 *
 * The defaults of a function's parameters are a method of their own Kotlin writes (`f$default`, a constructor taking a
 * `DefaultConstructorMarker`), called where a call leaves a parameter out: none calling it, every call names every
 * parameter, and the defaults are dead — but a constructor's of a class kept as JSON, Jackson's to call.
 *
 * What it reports is a method of the application's classes but the generated ones ([generated]), as
 * `<class>.<name><descriptor>`.
 */
class DeadMethods(
    /** The folders of the application's compiled classes. */
    private val classes: Collection<File>,
    /**
     * The folders of the compiled classes of the tests: their calls count as calls (owner, 2026-12-03: "the calls of the
     * tests are counted as ok"), their methods are never reported.
     */
    private val tests: Collection<File>,
    /** The jars and folders the application runs with: where the libraries' supertypes are read. */
    private val libraries: Collection<File>,
    /** Whether a class — by its internal name — is generated (jOOQ's, OpenAPI's): read, never reported. */
    private val generated: (String) -> Boolean,
) {
    private val declared = ArrayList<Declared>()
    private val read = HashMap<String, Read>()

    /** Every name and descriptor a class of the application calls or hands: `name + desc`. */
    private val called = HashSet<String>()

    /** Of every name and descriptor called or handed, the classes the calls name it of. */
    private val namedOf = HashMap<String, MutableSet<String>>()

    /** Every field a class of the application reads or writes, by name: a property used through its field. */
    private val fields = HashSet<String>()

    /** The names of the functions Kotlin inlined somewhere: called, though no call is left. */
    private val inlined = HashSet<String>()

    /** The classes of the libraries, by internal name, as their jars hold them. */
    private val inJars by lazy {
        val out = HashMap<String, File>()
        libraries
            .filter { it.isFile && it.extension == "jar" }
            .forEach { jar ->
                JarFile(jar).use { j ->
                    j.entries().asSequence().filter { it.name.endsWith(".class") }.forEach {
                        out.putIfAbsent(it.name.removeSuffix(".class"), jar)
                    }
                }
            }
        out
    }

    /** The supertypes of the classes of the libraries, read once: name to supertypes and methods. */
    private val libraryTypes = HashMap<String, Pair<List<String>, Set<String>>?>()

    /** The dead methods, sorted. */
    fun find(): List<String> {
        classes.filter { it.isDirectory }.forEach { dir ->
            dir.walk().filter { it.isFile && it.extension == "class" }.forEach { readClass(it.readBytes()) }
        }
        val own = declared.size
        applications += read.keys
        tests.filter { it.isDirectory }.forEach { dir ->
            dir.walk().filter { it.isFile && it.extension == "class" }.forEach { readClass(it.readBytes()) }
        }
        // The tests' own methods read for their calls alone
        declared.subList(own, declared.size).clear()
        storedAsJson = keptAsJson()
        migrations = migrationsOf()
        cardOnly = cardOnlyOf()
        val uncalled =
            declared.filter { d ->
                !generated(d.owner) &&
                    namedOfItsOwn(d) &&
                    d.name.removeSuffix(DEFAULTS) !in inlined &&
                    !entry(d) &&
                    !overrides(d)
            }
        val (inner, dead) = uncalled.partition(::throughField)
        readThroughField = inner.map(::named).sorted()
        return dead.map(::named).sorted()
    }

    /**
     * Of the last [find], the accessors no code calls of a property read through its field alone — within its class,
     * or a companion's in its outer class: what nothing outside reads, to be private, a public accessor no one calls.
     */
    var readThroughField: List<String> = emptyList()
        private set

    /**
     * The classes the application keeps as JSON: those marked so, and every class of the application among the types
     * of their properties and of their constructors' parameters, theirs too — what Jackson writes and reads of them.
     */
    var storedAsJson: Set<String> = emptySet()
        private set

    /**
     * The classes of the migrations of the databases: those Flyway runs (`V<n>__…`, and every class of the `db` package,
     * where the plugins' are), and every class only they call, transitively — a helper of a migration is a migration too.
     * They run on a database made by an older version alone, never on one a test makes of the schema.
     */
    var migrations: Set<String> = emptySet()
        private set

    private fun migrationsOf(): Set<String> {
        // Of a class and the classes nested in it as one: what calls them from outside it. A class called through a
        // supertype tells not who calls it; one made elsewhere for a migration to read is a migration's still
        val groups = declared.filter { !generated(it.owner) }.groupBy { outerOf(it.owner) }
        val out = groups.keys.filter(::isMigration).toHashSet()
        val called = groups.filterValues { own -> own.none { overridden(it) in applications } }.keys
        do {
            val more =
                called.filter { group ->
                    group !in out &&
                        groups.getValue(group).let { own ->
                            val callers =
                                own.filter { it.name != "<init>" }
                                    .flatMap { d -> callers["${d.owner}.${d.name}${d.desc}"].orEmpty() }
                                    .map(::classOf)
                                    .filter { it in applications }
                                    .map(::outerOf)
                                    .filter { it != group }
                            callers.isNotEmpty() && callers.all { it in out }
                        }
                }
            out += more
        } while (more.isNotEmpty())
        return out
    }

    /** The class of a method named `<class>.<name><descriptor>`. */
    private fun classOf(method: String) = method.substringBefore('(').substringBeforeLast('.')

    /** The classes of the card's work (`@OnCard`, of a class or of a file), and the classes nested in them. */
    private val onCard = HashSet<String>()

    /**
     * The methods of the card's work besides its classes: those only the card's work calls, transitively — what a
     * class of it reads of another, which runs where it runs alone —, and those only a migration calls, which runs on
     * an older database alone. Of `<class>.<name><descriptor>`.
     */
    var cardOnly: Set<String> = emptySet()
        private set

    private fun cardOnlyOf(): Set<String> {
        // The card's work, and the migrations, which run on an older database alone
        val card = { owner: String ->
            outerOf(owner) in migrations ||
                generateSequence(owner) { o -> o.substringBeforeLast('$', "").ifEmpty { null } }.any { it in onCard }
        }
        val out = HashSet<String>()
        val methods = declared.filter { !generated(it.owner) && !card(it.owner) }.map { "${it.owner}.${it.name}${it.desc}" }
        do {
            val more =
                methods.filter { m ->
                    m !in out &&
                        callers[m].orEmpty().filter { classOf(it) in applications && it != m }.let { called ->
                            called.isNotEmpty() && called.all { card(classOf(it)) || it in out }
                        }
                }
            out += more
        } while (more.isNotEmpty())
        return out
    }

    /** Whether the class [name] is one Flyway runs: of a name `V<n>__…`, its own nested classes, or of the `db` package. */
    private fun isMigration(name: String) = name.startsWith(MIGRATIONS_PACKAGE) || FLYWAY.containsMatchIn(outerOf(name))

    /** The class [name] is nested in, at its outermost; itself of one not nested. */
    private fun outerOf(name: String) = name.substringBefore('$')

    /** The classes of the application, not of its tests: a test of a migration makes nothing else one. */
    private val applications = HashSet<String>()

    /**
     * Of every method called — its class as the call names it, its name and descriptor — the methods calling it, named
     * so too.
     */
    private val callers = HashMap<String, MutableSet<String>>()

    /**
     * The classes whose static initializer makes their log alone (`private val log = LoggerFactory.getLogger(…)` of a
     * file): no method of the application's, run the first time the file logs.
     */
    val logOnly = HashSet<String>()

    private fun keptAsJson(): Set<String> {
        val out = read.filterValues { it.json }.keys.toHashSet()
        val todo = ArrayDeque(out)
        while (todo.isNotEmpty()) {
            val type = todo.removeFirst()
            declared
                .filter { it.owner == type && (it.name == "<init>" || ACCESSOR.matches(it.name)) }
                .flatMap { d -> TYPE.findAll(d.desc + d.signature.orEmpty()).map { it.groupValues[1] }.toList() }
                .filter { it in read && !generated(it) && out.add(it) }
                .forEach(todo::add)
        }
        return out
    }

    private fun named(d: Declared) = "${d.owner.replace('/', '.')}.${d.name}${d.desc}"

    /**
     * Whether no call names the method [d] of its class or of a class under it — a call of a class above it is the
     * override's ([overrides]): a method of the same name and descriptor of another class, called, leaves it dead.
     */
    private fun namedOfItsOwn(d: Declared): Boolean {
        val owners = namedOf[d.name + d.desc] ?: return true
        return owners.none { it == d.owner || d.owner in ancestorsOf(it) }
    }

    /** The classes and interfaces above the class [name], of the application and its tests, transitively. */
    private fun ancestorsOf(name: String): Set<String> =
        ancestors.getOrPut(name) {
            val out = HashSet<String>()
            val todo = ArrayDeque(listOf(name))
            while (todo.isNotEmpty()) {
                val r = read[todo.removeFirst()] ?: continue
                (listOfNotNull(r.superName) + r.interfaces).filter { out.add(it) }.forEach(todo::add)
            }
            out
        }

    private val ancestors = HashMap<String, Set<String>>()

    /** Whether [d] is what Kotlin writes of the defaults of a function's parameters or of a constructor's. */
    private fun defaults(d: Declared) =
        d.name.endsWith(DEFAULTS) || (d.name == "<init>" && d.desc.contains(DEFAULT_CONSTRUCTOR))

    /** Whether the frameworks or the virtual machine call the method [d] of their own. */
    private fun entry(d: Declared): Boolean {
        val own = read.getValue(d.owner)
        val enumOwn = own.access and Opcodes.ACC_ENUM != 0 && d.name in ENUM_METHODS
        val synthetic = d.access and (Opcodes.ACC_SYNTHETIC or Opcodes.ACC_BRIDGE) != 0
        // A data class's own: what a destructuring calls, and its copy
        val dataOwn = COMPONENT.matches(d.name) || d.name == "copy" || d.name == "copy$DEFAULTS"
        // What Jackson reads of a class kept as JSON
        val json = d.owner in storedAsJson && ACCESSOR.matches(d.name)
        if (defaults(d) && !dataOwn) return d.owner in storedAsJson
        return d.annotated ||
            json ||
            synthetic ||
            enumOwn ||
            dataOwn ||
            d.name.startsWith("<") ||
            // Kotlin's own: a lambda, an accessor of its own; an internal member's name keeps its module after a `$`
            '$' in d.name.substringBefore(INTERNAL) ||
            d.name == "main"
    }

    /**
     * Whether the method [d] is the accessor of a property used through its field: within its class, and of a companion's
     * property in its outer class, Kotlin reads the field itself.
     */
    private fun throughField(d: Declared): Boolean =
        ACCESSOR.matchEntire(d.name)?.groupValues?.get(2)?.let { p ->
            p in fields || p.replaceFirstChar(Char::lowercaseChar) in fields
        } ?: false

    /** Whether the method [d] overrides or implements one of a supertype of its class. */
    private fun overrides(d: Declared): Boolean = overridden(d) != null

    /** The supertype of the class of [d] whose method it overrides or implements; null of none. */
    private fun overridden(d: Declared): String? {
        if (d.access and (Opcodes.ACC_STATIC or Opcodes.ACC_PRIVATE) != 0) return null
        val seen = HashSet<String>()
        val todo = ArrayDeque(supertypesOf(d.owner))
        while (todo.isNotEmpty()) {
            val type = todo.removeFirst()
            if (!seen.add(type)) continue
            // Of the same name and as many arguments: a method of a generic supertype is erased to Object's
            if (methodsOf(type).any { it.startsWith(d.name + "(") && arity(it) == arity(d.name + d.desc) }) return type
            todo += supertypesOf(type)
        }
        return null
    }

    /** How many arguments the method of the [signature] — `name + desc` — takes. */
    private fun arity(signature: String): Int = org.objectweb.asm.Type.getArgumentTypes(signature.substring(signature.indexOf('('))).size

    private fun supertypesOf(type: String): List<String> =
        read[type]?.let { listOfNotNull(it.superName) + it.interfaces } ?: libraryType(type)?.first.orEmpty()

    private fun methodsOf(type: String): Set<String> =
        if (type in read) declared.filter { it.owner == type }.map { it.name + it.desc }.toSet()
        else libraryType(type)?.second.orEmpty()

    /** A class of a library or of the JDK: its supertypes and methods; null of one not found. */
    private fun libraryType(type: String): Pair<List<String>, Set<String>>? =
        libraryTypes.getOrPut(type) {
            val bytes =
                inJars[type]?.let { jar ->
                    JarFile(jar).use { j -> j.getInputStream(j.getJarEntry("$type.class")).readBytes() }
                } ?: ClassLoader.getSystemResourceAsStream("$type.class")?.use { it.readBytes() }
            bytes?.let { b ->
                val supers = ArrayList<String>()
                val methods = HashSet<String>()
                ClassReader(b)
                    .accept(
                        object : ClassVisitor(Opcodes.ASM9) {
                            override fun visit(
                                version: Int,
                                access: Int,
                                name: String,
                                signature: String?,
                                superName: String?,
                                interfaces: Array<out String>?,
                            ) {
                                superName?.let(supers::add)
                                interfaces?.let { supers += it }
                            }

                            override fun visitMethod(
                                access: Int,
                                name: String,
                                descriptor: String,
                                signature: String?,
                                exceptions: Array<out String>?,
                            ): MethodVisitor? {
                                methods += name + descriptor
                                return null
                            }
                        },
                        ClassReader.SKIP_CODE,
                    )
                supers to methods
            }
        }

    /** The class of the [bytes]: its methods declared, and every method its code calls or hands. */
    private fun readClass(bytes: ByteArray) {
        ClassReader(bytes).accept(ClassRead(), 0)
    }

    private inner class ClassRead : ClassVisitor(Opcodes.ASM9) {
        private lateinit var name: String
        private var superName: String? = null
        private var interfaces = emptyList<String>()
        private var access = 0
        private var json = false

        override fun visitAnnotation(descriptor: String, visible: Boolean): AnnotationVisitor? {
            if (descriptor == STORED_AS_JSON) json = true
            if (descriptor == ON_CARD) onCard += name
            return null
        }

        override fun visit(
            version: Int,
            access: Int,
            name: String,
            signature: String?,
            superName: String?,
            interfaces: Array<out String>?,
        ) {
            this.name = name
            this.superName = superName
            this.interfaces = interfaces?.toList().orEmpty()
            this.access = access
        }

        override fun visitMethod(
            access: Int,
            name: String,
            descriptor: String,
            signature: String?,
            exceptions: Array<out String>?,
        ): MethodVisitor = MethodRead(this.name, access, name, descriptor, signature)

        override fun visitEnd() {
            read[name] = Read(superName, interfaces, access, json)
        }
    }

    private inner class MethodRead(
        private val owner: String,
        private val access: Int,
        private val name: String,
        private val desc: String,
        private val signature: String?,
    ) : MethodVisitor(Opcodes.ASM9) {
        private var annotated = false

        /** Of a static initializer, whether all it does is make a log: a logger asked of slf4j, a field set to it. */
        private var logs = name == "<clinit>"

        override fun visitAnnotation(descriptor: String, visible: Boolean): AnnotationVisitor? {
            if (visible) annotated = true
            return null
        }

        override fun visitMethodInsn(opcode: Int, owner: String, name: String, descriptor: String, isInterface: Boolean) {
            called += name + descriptor
            namedOf.getOrPut(name + descriptor) { HashSet() } += owner
            callers.getOrPut("$owner.$name$descriptor") { HashSet() } += "${this.owner}.${this.name}${this.desc}"
            if (owner != LOGGER_FACTORY && owner != INTRINSICS) logs = false
        }

        override fun visitFieldInsn(opcode: Int, owner: String, name: String, descriptor: String) {
            fields += name
            if (opcode != Opcodes.PUTSTATIC) logs = false
        }

        override fun visitInsn(opcode: Int) {
            if (opcode != Opcodes.RETURN && opcode != Opcodes.DUP) logs = false
        }

        override fun visitIntInsn(opcode: Int, operand: Int) {
            logs = false
        }

        override fun visitVarInsn(opcode: Int, varIndex: Int) {
            logs = false
        }

        override fun visitTypeInsn(opcode: Int, type: String) {
            logs = false
        }

        override fun visitJumpInsn(opcode: Int, label: org.objectweb.asm.Label) {
            logs = false
        }

        // A function Kotlin inlines leaves no call, but a variable of its name where its body was put
        override fun visitLocalVariable(
            name: String,
            descriptor: String,
            signature: String?,
            start: org.objectweb.asm.Label,
            end: org.objectweb.asm.Label,
            index: Int,
        ) {
            if (name.startsWith(INLINED)) inlined += name.removePrefix(INLINED)
        }

        override fun visitInvokeDynamicInsn(
            name: String,
            descriptor: String,
            bootstrapMethodHandle: Handle,
            vararg bootstrapMethodArguments: Any?,
        ) {
            bootstrapMethodArguments.forEach {
                if (it is Handle) {
                    called += it.name + it.desc
                    namedOf.getOrPut(it.name + it.desc) { HashSet() } += it.owner
                    callers.getOrPut("${it.owner}.${it.name}${it.desc}") { HashSet() } += "$owner.$name$desc"
                }
            }
            logs = false
        }

        override fun visitLdcInsn(value: Any?) {
            if (value is Handle) {
                called += value.name + value.desc
                namedOf.getOrPut(value.name + value.desc) { HashSet() } += value.owner
            }
        }

        override fun visitEnd() {
            declared += Declared(owner, name, desc, signature, access, annotated)
            if (logs) logOnly += owner
        }
    }

    private companion object {
        /** The methods an enum is given of its own. */
        val ENUM_METHODS = setOf("values", "valueOf", "getEntries")

        /** The prefix of the variable Kotlin leaves where it inlined a function, its name after it. */
        const val INLINED = "${'$'}i${'$'}f${'$'}"

        /** The name's end of the function Kotlin writes of a function's defaults. */
        const val DEFAULTS = "${'$'}default"

        /** The last parameter of the constructor Kotlin writes of a constructor's defaults. */
        const val DEFAULT_CONSTRUCTOR = "Lkotlin/jvm/internal/DefaultConstructorMarker;"

        /** What follows the name of an internal member in the class: its module's, of the application's package. */
        const val INTERNAL = "${'$'}io_github_vlsergey_recommend4me"

        /** The annotation of a class of the card's work. */
        const val ON_CARD = "Lio/github/vlsergey/recommend4me/matrix/OnCard;"

        /** The package of the plugins' migrations, `db/<plugin>`; and the name of a class of one Flyway runs. */
        const val MIGRATIONS_PACKAGE = "db/"
        val FLYWAY = Regex("(^|/)V[0-9]+__[^/]*$")

        /** Who makes a log, and Kotlin's checks of what a call gives. */
        const val LOGGER_FACTORY = "org/slf4j/LoggerFactory"
        const val INTRINSICS = "kotlin/jvm/internal/Intrinsics"

        /** A data class's methods of its properties, in their order. */
        val COMPONENT = Regex("component[0-9]+")

        /** The annotation of a class the application keeps as JSON. */
        const val STORED_AS_JSON = "Lio/github/vlsergey/recommend4me/database/StoredAsJson;"

        /** A class named in a descriptor or a generic signature. */
        val TYPE = Regex("L([A-Za-z0-9_/${'$'}]+)[;<]")

        /** An accessor of a property: its prefix and the property's name. */
        val ACCESSOR = Regex("(get|set|is)([A-Z].*)")
    }
}
