package dev.vibe.fabric.extension;

/** API version 1 entrypoint for Fabric 26.4 Vibe extensions loaded from vibe/extensions-jar/. */
@FunctionalInterface
public interface VibeExtension {
    void initialize(ExtensionContext context) throws Exception;
}
