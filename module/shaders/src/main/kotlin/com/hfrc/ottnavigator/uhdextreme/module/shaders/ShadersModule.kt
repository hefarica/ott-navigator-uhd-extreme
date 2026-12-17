package com.hfrc.ottnavigator.uhdextreme.module.shaders

/**
 * Identity of the `:module:shaders` module.
 *
 * The real API lives in [ShaderChains], [FrameBudgetController], [GlesEffectFactory],
 * [MpvShaderDescriptor] and [ShaderAssets]; this object keeps the Gradle-module identity that
 * the registry wiring uses.
 */
object ShadersModule {
    /** The module id declared by the Gradle wiring; matches `:core:modules` `ModuleId.SHADERS.wire`. */
    const val MODULE_ID: String = "module-shaders"
}
