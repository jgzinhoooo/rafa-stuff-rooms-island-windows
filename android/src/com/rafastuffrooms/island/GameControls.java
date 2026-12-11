package com.rafastuffrooms.island;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

final class GameControls {
    static final class Entry {
        final String keys;
        final String action;

        Entry(String keys, String action) {
            this.keys = keys;
            this.action = action;
        }
    }

    private static final String MOVE = "W · A · S · D";
    private static final String JUMP = "Espaço";
    private static final String LEFT_MOUSE = "Mouse esquerdo";
    private static final String RIGHT_MOUSE = "Mouse direito";

    private static final List<Entry> MINECRAFT = controls(
        MOVE, "Movimentar", JUMP, "Pular", "Ctrl esquerdo", "Correr", "Shift esquerdo", "Agachar",
        "E", "Inventário", "1–9", "Selecionar item", LEFT_MOUSE, "Atacar ou minerar",
        RIGHT_MOUSE, "Usar ou colocar bloco"
    );
    private static final List<Entry> ROBLOX = controls(
        MOVE, "Movimentar", JUMP, "Pular", "Segurar mouse direito", "Girar a câmera clássica",
        "Roda do mouse", "Aproximar ou afastar a câmera", "Esc", "Menu do Roblox", "F11", "Tela cheia"
    );
    private static final List<Entry> FORTNITE = controls(
        MOVE, "Movimentar", JUMP, "Pular", LEFT_MOUSE, "Atacar", RIGHT_MOUSE, "Mirar",
        "R", "Recarregar", "M", "Mapa", "Esc", "Menu e configurações"
    );
    private static final List<Entry> VALORANT = controls(
        MOVE, "Movimentar", "Shift esquerdo", "Andar", "Ctrl esquerdo", "Agachar", JUMP, "Pular",
        "R", "Recarregar", "Q · E · C · X", "Habilidades", "B", "Menu de compra", "Tab", "Placar"
    );
    private static final List<Entry> COUNTER_STRIKE = controls(
        MOVE, "Movimentar", JUMP, "Pular", "Shift esquerdo", "Andar", LEFT_MOUSE, "Atirar",
        "R", "Recarregar", "E", "Usar", "B", "Menu de compra", "Tab", "Placar"
    );
    private static final List<Entry> GTA = controls(
        MOVE, "Movimentar ou dirigir", JUMP, "Pular a pé", "Shift esquerdo", "Correr a pé",
        "F", "Entrar ou sair do veículo", "V", "Trocar a câmera", "Segurar Tab", "Selecionar arma",
        "M", "Menu de interação no GTA Online"
    );
    private static final List<Entry> ARMA = controls(
        MOVE, "Movimentar", "M", "Mapa", "I", "Inventário", "R", "Recarregar",
        "Ctrl esquerdo + W/S", "Ajustar a altura da postura", "Esc", "Menu"
    );

    private GameControls() {}

    static List<Entry> forGame(String gameName) {
        String name = gameName == null ? "" : gameName.trim().toLowerCase(Locale.ROOT);
        switch (name) {
            case "minecraft": return MINECRAFT;
            case "roblox": return ROBLOX;
            case "fortnite": return FORTNITE;
            case "valorant": return VALORANT;
            case "cs2":
            case "counter-strike 2": return COUNTER_STRIKE;
            case "gta v":
            case "gta online":
            case "fivem": return GTA;
            case "arma 3": return ARMA;
            default: return Collections.emptyList();
        }
    }

    private static List<Entry> controls(String... pairs) {
        List<Entry> entries = new ArrayList<>(pairs.length / 2);
        for (int index = 0; index < pairs.length; index += 2) {
            entries.add(new Entry(pairs[index], pairs[index + 1]));
        }
        return Collections.unmodifiableList(entries);
    }
}
