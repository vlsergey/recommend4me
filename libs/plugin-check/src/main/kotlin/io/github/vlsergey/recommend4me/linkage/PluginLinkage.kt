package io.github.vlsergey.recommend4me.linkage

import java.lang.classfile.ClassFile
import java.lang.classfile.ClassModel
import java.lang.classfile.MethodModel
import java.lang.classfile.Opcode
import java.lang.classfile.constantpool.ClassEntry
import java.lang.classfile.constantpool.InterfaceMethodRefEntry
import java.lang.classfile.constantpool.MemberRefEntry
import java.lang.classfile.constantpool.MethodHandleEntry
import java.lang.classfile.constantpool.NameAndTypeEntry
import java.lang.classfile.instruction.FieldInstruction
import java.lang.classfile.instruction.InvokeInstruction
import java.lang.invoke.MethodHandleInfo
import java.lang.invoke.MethodHandles
import java.lang.invoke.MethodType
import java.lang.reflect.Modifier
import java.nio.file.Path
import java.util.jar.JarFile

/**
 * Check the plugin's references against the actual runtime before Spring discovers its beans. Resolve JVM descriptors,
 * including Kotlin bridges, using the launcher loader. No initializer or method is invoked.
 */
internal class PluginLinkage(private val loader: ClassLoader) {
    private val parser = ClassFile.of()
    private val lookup = MethodHandles.publicLookup()
    private val types = HashMap<String, Class<*>>()
    private val resolved = HashSet<String>()
    private lateinit var contents: Set<String>
    private var checking = ""

    fun check(path: Path) {
        try {
            JarFile(path.toFile(), false, JarFile.OPEN_READ, Runtime.version()).use { jar ->
                val entries =
                    jar.versionedStream()
                        .filter { it.name.endsWith(".class") && it.name != "module-info.class" }
                        .toList()
                contents = entries.mapTo(hashSetOf()) { it.name.removeSuffix(".class") }
                for (entry in entries) {
                    checking = entry.name
                    inspect(jar.getInputStream(entry).use { parser.parse(it.readAllBytes()) })
                }
            }
        } catch (e: ReflectiveOperationException) {
            incompatible(path, e)
        } catch (e: LinkageError) {
            incompatible(path, e)
        } catch (e: TypeNotPresentException) {
            incompatible(path, e)
        } catch (e: IllegalArgumentException) {
            incompatible(path, e)
        }
    }

    private fun incompatible(path: Path, cause: Throwable): Nothing =
        throw IllegalStateException(
            "Incompatible plugin $path at $checking. ${cause.message}. Rebuild the plugin with the installed API.",
            cause,
        )

    private fun external(name: String) = name.startsWith(ROOT) && name !in contents

    private fun type(name: String): Class<*> =
        types.getOrPut(name) {
            Class.forName(name.replace('/', '.'), false, loader)
        }

    private fun inspect(model: ClassModel) {
        for (entry in model.constantPool()) {
            when (entry) {
                is ClassEntry -> referenced(entry.asInternalName())
                is NameAndTypeEntry -> descriptor(entry.type().stringValue())
                is MethodHandleEntry -> member(entry.reference(), entry.kind())
                else -> Unit
            }
        }
        for (field in model.fields()) descriptor(field.fieldType().stringValue())
        for (method in model.methods()) inspectMethod(method)
        if (!Modifier.isAbstract(model.flags().flagsMask())) implementation(model.thisClass().asInternalName())
    }

    private fun inspectMethod(method: MethodModel) {
        descriptor(method.methodType().stringValue())
        val code = method.code().orElse(null) ?: return
        for (instruction in code) {
            when (instruction) {
                is InvokeInstruction -> {
                    val kind =
                        if (instruction.opcode() == Opcode.INVOKESTATIC) MethodHandleInfo.REF_invokeStatic
                        else MethodHandleInfo.REF_invokeVirtual
                    member(instruction.method(), kind)
                }
                is FieldInstruction -> member(instruction.field(), instruction.opcode().kindForField())
                else -> Unit
            }
        }
    }

    private fun referenced(name: String) {
        if (external(name)) {
            checking = name
            type(name)
        } else if (name.startsWith('[')) {
            descriptor(name)
        }
    }

    // A type used only in a method or field descriptor need not have a Class entry of its own.
    private fun descriptor(value: String) {
        var start = value.indexOf("L$ROOT")
        while (start >= 0) {
            val end = value.indexOf(';', start)
            require(end > start) { "Invalid descriptor $value" }
            referenced(value.substring(start + 1, end))
            start = value.indexOf("L$ROOT", end)
        }
    }

    // An older concrete class can still load after an abstract method was added to its interface.
    private fun implementation(name: String) {
        checking = name
        val missing =
            type(name).methods.firstOrNull {
                Modifier.isAbstract(it.modifiers) && it.declaringClass.name.startsWith(PACKAGE)
            }
        require(missing == null) { "Missing implementation of $missing" }
    }

    private fun member(ref: MemberRefEntry, kind: Int) {
        val owner = ref.owner().asInternalName()
        if (!external(owner)) return
        val name = ref.name().stringValue()
        val descriptor = ref.type().stringValue()
        val symbol = "$owner.$name$descriptor"
        if (!resolved.add("$kind $symbol")) return
        checking = symbol
        val target = type(owner)
        if (descriptor.startsWith('(')) {
            require(target.isInterface == (ref is InterfaceMethodRefEntry)) { "Class/interface mismatch" }
            val signature = MethodType.fromMethodDescriptorString(descriptor, loader)
            when {
                name == "<init>" -> lookup.findConstructor(target, signature)
                kind == MethodHandleInfo.REF_invokeStatic -> lookup.findStatic(target, name, signature)
                else -> lookup.findVirtual(target, name, signature)
            }
        } else {
            val field = MethodType.fromMethodDescriptorString("()$descriptor", loader).returnType()
            when (kind) {
                MethodHandleInfo.REF_getStatic -> lookup.findStaticGetter(target, name, field)
                MethodHandleInfo.REF_putStatic -> lookup.findStaticSetter(target, name, field)
                MethodHandleInfo.REF_putField -> lookup.findSetter(target, name, field)
                else -> lookup.findGetter(target, name, field)
            }
        }
    }

    private fun Opcode.kindForField(): Int =
        when (this) {
            Opcode.GETSTATIC -> MethodHandleInfo.REF_getStatic
            Opcode.PUTSTATIC -> MethodHandleInfo.REF_putStatic
            Opcode.PUTFIELD -> MethodHandleInfo.REF_putField
            else -> MethodHandleInfo.REF_getField
        }

    private companion object {
        const val ROOT = "io/github/vlsergey/recommend4me/"
        const val PACKAGE = "io.github.vlsergey.recommend4me."
    }
}
