package com.cultivate.cropjournal.client;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.settings.GameSettings;
import net.minecraft.client.settings.KeyBinding;

import org.lwjgl.input.Keyboard;

import cpw.mods.fml.client.registry.ClientRegistry;

/** The journal's keys, unbound until set in Controls. */
public final class Keys {

    private static final String CATEGORY = "key.categories.cropjournal";

    /** Opens the journal, or the page of the crop looked at or under the mouse. */
    public static final KeyBinding OPEN = new KeyBinding("key.cropjournal.open", Keyboard.KEY_NONE, CATEGORY);
    /** Adds the crop looked at, held, or under the mouse to the journal. */
    public static final KeyBinding ADD = new KeyBinding("key.cropjournal.add", Keyboard.KEY_NONE, CATEGORY);

    /** The Controlling methods looked up so far; the tooltip asks for the key name every frame. */
    private static final Map<String, Method> CONTROLLING_METHODS = new HashMap<>();
    private static boolean missingControlling;

    private Keys() {}

    static void register() {
        ClientRegistry.registerKeyBinding(OPEN);
        ClientRegistry.registerKeyBinding(ADD);
    }

    /**
     * The key's name with its modifier, such as "K" or "Ctrl + A", or null when it is unbound. The modifier comes from
     * the Controlling mod, which adds them to key bindings; without it the plain key name.
     */
    public static String name(KeyBinding key) {
        if (key.getKeyCode() == Keyboard.KEY_NONE) return null;
        Object name = controlling(key, "controlling$getDisplayName");
        return name instanceof String text && !text.isEmpty() ? text
            : GameSettings.getKeyDisplayString(key.getKeyCode());
    }

    /** True when the key is bound, is this key code and its modifier (with the Controlling mod) is held. */
    public static boolean is(KeyBinding key, int keyCode) {
        if (key.getKeyCode() == Keyboard.KEY_NONE || key.getKeyCode() != keyCode) return false;
        return !(controlling(key, "controlling$isModifierActive") instanceof Boolean active) || active;
    }

    /** Calls a method the Controlling mod adds to key bindings; null without Controlling. */
    private static Object controlling(KeyBinding key, String name) {
        if (missingControlling) return null;
        try {
            Method method = CONTROLLING_METHODS.get(name);
            if (method == null) {
                method = KeyBinding.class.getMethod(name);
                CONTROLLING_METHODS.put(name, method);
            }
            return method.invoke(key);
        } catch (NoSuchMethodException e) {
            missingControlling = true;
            return null;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }
}
