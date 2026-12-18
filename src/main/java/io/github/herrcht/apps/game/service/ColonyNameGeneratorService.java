package io.github.herrcht.apps.game.service;

import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.List;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;

@Service
public class ColonyNameGeneratorService {

    private static final List<String> ROOTS = List.of(
            "Aethel", "Altair", "Astra", "Aurelia", "Boreas",
            "Caelum", "Corvus", "Cygnus", "Draco", "Elysium",
            "Helios", "Horizon", "Hyperion", "Kestrel", "Kryos",
            "Lyra", "Meridian", "Nexus", "Nova", "Orion",
            "Polaris", "Proxima", "Rigel", "Solis", "Tarsis",
            "Valen", "Vanguard", "Vega", "Veritas", "Zenith"
    );

    private static final List<String> SUFFIXES = List.of(
            "Prime", "Alpha", "Beta", "Gamma", "Delta",
            "I", "II", "III", "IV", "V", "VII", "IX",
            "Major", "Minor", "Core", "Haven", "Bastion", "Reach"
    );

    private static final int MAX_GENERATION_ATTEMPTS = 25;

    private final RandomGenerator random;

    public ColonyNameGeneratorService() {
        this(new SecureRandom());
    }

    public ColonyNameGeneratorService(RandomGenerator random) {
        this.random = random;
    }

    /**
     * Gera um nome inicial aleatório para uma nova colônia sem verificar unicidade.
     */
    public String generateName() {
        String root = ROOTS.get(random.nextInt(ROOTS.size()));
        String suffix = SUFFIXES.get(random.nextInt(SUFFIXES.size()));
        return root + " " + suffix;
    }

    /**
     * Gera um nome inicial único testando contra o predicado de existência informado.
     * Caso haja colisão após múltiplas tentativas, anexa um discriminador numérico curto.
     */
    public String generateUniqueName(Predicate<String> alreadyExists) {
        for (int attempt = 0; attempt < MAX_GENERATION_ATTEMPTS; attempt++) {
            String candidate = generateName();
            if (!alreadyExists.test(candidate)) {
                return candidate;
            }
        }

        String fallbackBase = generateName();
        int tag = 100 + random.nextInt(900);
        return fallbackBase + "-" + tag;
    }
}