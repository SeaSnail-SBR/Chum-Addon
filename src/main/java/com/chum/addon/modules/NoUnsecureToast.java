package com.chum.addon.modules;


import meteordevelopment.meteorclient.systems.modules.Category;
import meteordevelopment.meteorclient.systems.modules.Module;

public class NoUnsecureToast extends Module {
    public NoUnsecureToast(Category category) {
        super(category, "NoUnverifiedToast", "Hides the 'Chat messages can't be verified' popup when joining servers.");
    }
}
