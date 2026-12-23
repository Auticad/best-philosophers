package it.bestphilosophers.config;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.PositiveOrZero;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app")
@Validated
public record AppProperties(@NotNull Ai ai, @NotNull Limits limits, @NotNull Bootstrap bootstrap,
                            @NotNull Security security, @NotNull External external) {

    /** Dollari per milione di token. */
    public record Price(@NotNull BigDecimal input, @NotNull BigDecimal output) {
    }

    public record External(boolean enabled, @NotNull List<String> allowedHosts) {
    }

    /** Le chiavi restano nel backend: l'interfaccia sa solo se ci sono, mai quali sono. */
    public record Ai(@Pattern(regexp = "anthropic|openai") String chatProvider, String anthropicApiKey,
                     String openaiApiKey, String anthropicModel, String openaiModel, String embeddingModel,
                     String anthropicBaseUrl, String openaiBaseUrl, String anthropicThinking,
                     String openaiReasoningEffort,
                     @NotNull Map<String, Price> prices, @NotNull BigDecimal eurPerUsd) {

        public boolean anthropicChat() {
            return "anthropic".equals(chatProvider);
        }

        public String chatModel() {
            return anthropicChat() ? anthropicModel : openaiModel;
        }

        public boolean hasChatKey() {
            return anthropicChat() ? hasAnthropicKey() : hasOpenaiKey();
        }

        public boolean hasAnthropicKey() {
            return anthropicApiKey != null && !anthropicApiKey.isBlank();
        }

        public boolean hasOpenaiKey() {
            return openaiApiKey != null && !openaiApiKey.isBlank();
        }

        @Override
        public String toString() {
            return "Ai[chatProvider=" + chatProvider + ", chiavi nascoste]";
        }
    }

    /** Tetti decisi per il progetto: euro a settimana (da lunedi') e domande al giorno. */
    public record Limits(@NotNull @PositiveOrZero BigDecimal weeklyMaxEur, @Min(0) int dailyMaxRequests) {
    }

    public record Bootstrap(String adminUsername, String adminPassword) {

        @Override
        public String toString() {
            return "Bootstrap[adminUsername=" + adminUsername + ", password nascosta]";
        }
    }

    public record Security(int loginMaxAttempts, int loginWindowMinutes) {
    }
}
