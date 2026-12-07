package gamifier;

import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

/**
 * AI Service for getting savings advice from FreeLLMAPI (OpenAI-compatible endpoint).
 * Uses Java's built-in HttpClient (JDK 11+).
 * Logs all conversations to ai_chats.txt
 */
public class AIService {
    // FreeLLMAPI configuration - easily changeable
    private static final String API_BASE_URL = "http://127.0.0.1:31415/v1";
    private static final String API_KEY = "freellmapi-01285609308905d8776ad2370c224945908dbdd54541eda6";
    private static final String MODEL = "auto";
    private static final String LOG_FILE = "ai_chats.txt";
    
    private static final String CHAT_COMPLETIONS_URL = API_BASE_URL + "/chat/completions";
    
    private final HttpClient httpClient;

    public AIService() {
        this.httpClient = HttpClient.newHttpClient();
    }

    /**
     * Get AI savings advice for a specific goal.
     * Logs all conversations to ai_chats.txt
     * 
     * @param username the username of the user asking for advice
     * @param goalName the name of the goal
     * @param target the target amount
     * @param current the current amount saved
     * @return AI advice as a String
     */
    public String getSavingsAdvice(String username, String goalName, double target, double current) {
        try {
            String prompt = buildPrompt(goalName, target, current);
            String jsonPayload = buildJsonPayload(prompt);
            
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(CHAT_COMPLETIONS_URL))
                    .header("Content-Type", "application/json")
                    .header("Authorization", "Bearer " + API_KEY)
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
            
            String aiResponse;
            if (response.statusCode() == 200) {
                aiResponse = extractTextFromResponse(response.body());
            } else {
                aiResponse = "Error: API returned status " + response.statusCode() + " - " + response.body();
            }
            
            // Log the conversation to file with username
            logConversation(username, goalName, target, current, aiResponse);
            
            return aiResponse;
        } catch (IOException | InterruptedException e) {
            String errorMsg = "Error connecting to AI service: " + e.getMessage();
            // Still attempt to log the error
            logConversation(username, goalName, target, current, errorMsg);
            return errorMsg;
        }
    }

    /**
     * Overloaded method for backward compatibility if called without username.
     */
    public String getSavingsAdvice(String goalName, double target, double current) {
        return getSavingsAdvice("User", goalName, target, current);
    }

    /**
     * Log user query and AI response to ai_chats.txt
     * Uses append mode to preserve previous logs.
     */
    private void logConversation(String username, String goalName, double target, double current, String aiResponse) {
        try (BufferedWriter writer = new BufferedWriter(new FileWriter(LOG_FILE, true))) {
            // Build user log string
            String userLog = "Goal: " + goalName + ", Target: $" + target + ", Current: $" + current;
            
            // Write Username entry with quotes instead of "User"
            writer.write(username + " - \"" + userLog + "\"");
            writer.newLine();
            
            // Write AI entry with quotes
            writer.write("AI - \"" + aiResponse + "\"");
            writer.newLine();
            
            // Write blank line between entries
            writer.newLine();
            
            writer.flush();
        } catch (IOException e) {
            System.err.println("Failed to write to log file: " + e.getMessage());
            // Don't throw - allow the method to continue and return AI response
        }
    }

    /**
     * Build the prompt for the AI.
     */
    private String buildPrompt(String goalName, double target, double current) {
        double progress = target > 0 ? (current / target) * 100 : 0;
        double remaining = target - current;
        
        return String.format(
            "You are a friendly personal finance coach. Give concise, encouraging savings advice for this goal:\n\n" +
            "Goal: %s\n" +
            "Target: $%.2f\n" +
            "Current: $%.2f\n" +
            "Progress: %.1f%%\n" +
            "Remaining: $%.2f\n\n" +
            "Provide 3 specific, actionable tips to help reach this goal faster. " +
            "Keep it under 200 words. Be encouraging and practical.",
            goalName, target, current, progress, remaining
        );
    }

    /**
     * Build JSON payload for OpenAI-compatible chat completions API.
     */
    private String buildJsonPayload(String prompt) {
        return String.format(
            "{\"model\":\"%s\",\"messages\":[{\"role\":\"user\",\"content\":\"%s\"}]}",
            MODEL, escapeJson(prompt)
        );
    }

    /**
     * Escape special characters for JSON.
     */
    private String escapeJson(String input) {
        return input
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t");
    }

    /**
     * Extract text from OpenAI-compatible API JSON response.
     * Expected format: {"choices":[{"message":{"content":"..."}}]}
     * Simple string parsing without external JSON libraries.
     */
    private String extractTextFromResponse(String jsonResponse) {
        try {
            // Look for "content":"..." pattern in choices array
            String searchPattern = "\"content\":\"";
            int startIndex = jsonResponse.indexOf(searchPattern);
            
            if (startIndex == -1) {
                // Try alternative pattern with space
                searchPattern = "\"content\": \"";
                startIndex = jsonResponse.indexOf(searchPattern);
            }
            
            if (startIndex == -1) {
                return "Could not parse AI response.";
            }
            
            startIndex += searchPattern.length();
            int endIndex = jsonResponse.indexOf("\"", startIndex);
            
            // Handle escaped quotes in the text
            while (endIndex > 0 && jsonResponse.charAt(endIndex - 1) == '\\') {
                endIndex = jsonResponse.indexOf("\"", endIndex + 1);
            }
            
            if (endIndex == -1) {
                return "Could not parse AI response.";
            }
            
            String extracted = jsonResponse.substring(startIndex, endIndex);
            
            // Unescape JSON characters
            return unescapeJson(extracted);
            
        } catch (Exception e) {
            return "Error parsing AI response: " + e.getMessage();
        }
    }

    /**
     * Unescape JSON characters.
     */
    private String unescapeJson(String input) {
        return input
            .replace("\\n", "\n")
            .replace("\\\"", "\"")
            .replace("\\\\", "\\")
            .replace("\\t", "\t")
            .replace("\\r", "\r");
    }
}