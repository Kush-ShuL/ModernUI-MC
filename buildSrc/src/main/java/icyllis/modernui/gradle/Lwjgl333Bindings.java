package icyllis.modernui.gradle;

import org.gradle.api.GradleException;
import org.gradle.api.artifacts.transform.*;
import org.gradle.api.file.FileSystemLocation;
import org.gradle.api.provider.Provider;
import org.gradle.api.tasks.PathSensitive;
import org.gradle.api.tasks.PathSensitivity;
import org.objectweb.asm.*;
import org.objectweb.asm.tree.*;
import org.objectweb.asm.tree.analysis.*;

import java.io.IOException;
import java.nio.file.*;
import java.util.List;

/** Adapts the framework's native calls to the bindings shipped by Minecraft 1.21.10. */
@CacheableTransform
public abstract class Lwjgl333Bindings implements TransformAction<TransformParameters.None> {
    private static final List<String> CALLERS = List.of(
            "icyllis/modernui/util/Parcel",
            "icyllis/modernui/core/windows/WindowsNativeWindowBorder$WndProc",
            "icyllis/arc3d/engine/GpuBufferPool",
            "icyllis/arc3d/vulkan/VulkanCommandBuffer",
            "icyllis/arc3d/vulkan/VulkanCommandBuffer$SetBindingState",
            "icyllis/arc3d/vulkan/VulkanPrimaryCommandBuffer"
    );

    @InputArtifact
    @PathSensitive(PathSensitivity.NAME_ONLY)
    public abstract Provider<FileSystemLocation> getInputArtifact();

    @Override
    public void transform(TransformOutputs outputs) {
        var input = getInputArtifact().get().getAsFile();
        var output = outputs.file(input.getName()).toPath();
        try {
            Files.copy(input.toPath(), output);
            try (var jar = FileSystems.newFileSystem(output)) {
                for (String caller : CALLERS) {
                    var entry = jar.getPath(caller + ".class");
                    if (Files.exists(entry)) {
                        var timestamp = Files.getLastModifiedTime(entry);
                        Files.write(entry, adapt(Files.readAllBytes(entry)));
                        Files.setLastModifiedTime(entry, timestamp);
                    }
                }
            }
        } catch (IOException | AnalyzerException e) {
            throw new GradleException("Could not adapt LWJGL bindings in " + input.getName(), e);
        }
    }

    private static byte[] adapt(byte[] bytes) throws AnalyzerException {
        var reader = new ClassReader(bytes);
        var type = new ClassNode();
        reader.accept(type, 0);
        for (var method : type.methods) {
            var instructions = method.instructions.toArray();
            Frame<SourceValue>[] originalFrames = null;
            for (int i = 0; i < instructions.length; i++) {
                if (!(instructions[i] instanceof MethodInsnNode call)) continue;
                if (call.owner.equals("org/lwjgl/system/MemoryUtil")) {
                    if (call.name.equals("memFree") || call.name.equals("memAddress0")) {
                        call.desc = call.desc.replace("Ljava/nio/ByteBuffer;", "Ljava/nio/Buffer;")
                                .replace("Ljava/nio/IntBuffer;", "Ljava/nio/Buffer;")
                                .replace("Ljava/nio/LongBuffer;", "Ljava/nio/Buffer;");
                    }
                } else if (call.owner.equals("org/lwjgl/system/windows/User32") &&
                        (call.name.equals("SetWindowLongPtr") || call.name.equals("SetWindowPos")) &&
                        call.desc.startsWith("(Ljava/nio/IntBuffer;")) {
                    // The framework passes null for the optional last-error output. 3.3.3 omits it.
                    if (originalFrames == null) {
                        originalFrames = new Analyzer<>(new SourceInterpreter()).analyze(type.name, method);
                    }
                    var frame = originalFrames[i];
                    var errorArg = frame.getStack(frame.getStackSize() - Type.getArgumentTypes(call.desc).length);
                    var source = errorArg.insns.iterator().next();
                    if (errorArg.insns.size() != 1 || source.getOpcode() != Opcodes.ACONST_NULL) {
                        throw new GradleException("Expected an unused last-error output in " + type.name + "." + method.name);
                    }
                    method.instructions.remove(source);
                    call.desc = "(" + call.desc.substring("(Ljava/nio/IntBuffer;".length());
                }
            }
        }
        var writer = new ClassWriter(reader, 0);
        type.accept(writer);
        return writer.toByteArray();
    }
}
