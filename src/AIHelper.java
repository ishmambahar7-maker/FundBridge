import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

/**
 * The ONLY class that talks to the AI (ILMU API, OpenAI-compatible).
 * JSON is built and read with String methods only, no library.
 * Any problem (no key, no internet, bad reply) becomes an AIServiceException.
 */
public class AIHelper {
    public static final String CONFIG_FILE = "config.txt";
    public static final String LOG_FILE = "ai_log.txt";
    public static final int TIMEOUT_MS = 30000;
    public static final String PLAIN_TEXT_RULE =
            "\n\nReply in plain text, no Markdown (no asterisks, no # headings, no bold), and follow the format exactly.";

    /** Sends one prompt and returns the AI's reply text. */
    public static String ask(String prompt) throws AIServiceException {
        String url = readConfig("API_URL");
        String key = readConfig("API_KEY");
        String model = readConfig("MODEL");
        if (key.isEmpty() || key.indexOf("paste") >= 0) {
            throw new AIServiceException("No AI key set up in config.txt.");
        }

        String body = "{\"model\":\"" + escape(model) + "\",\"messages\":[{\"role\":\"user\",\"content\":\""
                + escape(prompt + PLAIN_TEXT_RULE) + "\"}]}";

        try {
            HttpURLConnection con = (HttpURLConnection) URI.create(url).toURL().openConnection();
            con.setRequestMethod("POST");
            con.setConnectTimeout(TIMEOUT_MS);
            con.setReadTimeout(TIMEOUT_MS);
            con.setDoOutput(true);
            con.setRequestProperty("Content-Type", "application/json");
            con.setRequestProperty("Authorization", "Bearer " + key);

            OutputStream os = con.getOutputStream();
            os.write(body.getBytes(StandardCharsets.UTF_8));
            os.close();

            int code = con.getResponseCode();
            if (code != 200) {
                throw new AIServiceException("The AI service returned error " + code + ".");
            }
            String json = "";
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(con.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) json += line;
            }
            return parseContent(json);
        } catch (IOException e) {
            throw new AIServiceException("Could not connect to the AI service (" + e.getMessage() + ").");
        } catch (IllegalArgumentException e) {
            throw new AIServiceException("API_URL in config.txt is not a valid address.");
        }
    }

    public static final String DEFAULT_API_URL = "https://api.ilmu.ai/v1/chat/completions";
    public static final String DEFAULT_MODEL = "ilmu-glm-5.3";

    /**
     * Reads a setting: first KEY=value from config.txt (when that file exists), otherwise the
     * environment variable with the same name (used on Render, where there is no config.txt).
     * API_URL and MODEL fall back to the ILMU defaults; only a missing API_KEY is an error.
     */
    public static String readConfig(String key) throws AIServiceException {
        String value = null;
        File file = new File(CONFIG_FILE);
        if (file.exists()) {
            try (BufferedReader reader = new BufferedReader(new FileReader(file))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    line = line.trim();
                    if (line.indexOf(key + "=") == 0) {
                        value = line.substring(key.length() + 1).trim();
                        break;
                    }
                }
            } catch (IOException e) {
                throw new AIServiceException("Could not read config.txt.");
            }
        } else {
            value = System.getenv(key);
        }
        if (value != null && !value.trim().isEmpty()) return value.trim();

        if (key.equals("API_URL")) return DEFAULT_API_URL;
        if (key.equals("MODEL")) return DEFAULT_MODEL;
        if (key.equals("API_KEY")) {
            throw new AIServiceException("No AI key found. Put API_KEY in config.txt or set the API_KEY environment variable.");
        }
        throw new AIServiceException("No " + key + " found in config.txt or the environment.");
    }

    /** Makes text safe inside a JSON string: \ and " get a backslash, new lines become \n. */
    public static String escape(String text) {
        String out = "";
        for (int i = 0; i < text.length(); i++) {
            char ch = text.charAt(i);
            if (ch == '\\') out += "\\\\";
            else if (ch == '"') out += "\\\"";
            else if (ch == '\n') out += "\\n";
            else if (ch == '\r') continue;
            else if (ch == '\t') out += " ";
            else out += ch;
        }
        return out;
    }

    /**
     * Finds "message", then "content" after it, and reads the text up to the first
     * quote that is not escaped, turning \n \" \\ back into real characters.
     */
    public static String parseContent(String json) throws AIServiceException {
        int message = json.indexOf("\"message\"");
        if (message < 0) throw new AIServiceException("The AI reply had no message.");
        int content = json.indexOf("\"content\"", message);
        if (content < 0) throw new AIServiceException("The AI reply had no content.");

        // skip past "content", the colon and any spaces to reach the opening quote
        int i = content + 9;
        while (i < json.length() && (json.charAt(i) == ':' || json.charAt(i) == ' ')) i++;
        if (i >= json.length() || json.charAt(i) != '"') throw new AIServiceException("The AI reply was empty.");
        i++;

        String text = "";
        while (i < json.length()) {
            char ch = json.charAt(i);
            if (ch == '\\' && i + 1 < json.length()) {
                char next = json.charAt(i + 1);
                if (next == 'n') text += "\n";
                else if (next == 't') text += " ";
                else if (next == 'r') text += "";
                else if (next == 'u' && i + 5 < json.length()) {
                    text += (char) Integer.parseInt(json.substring(i + 2, i + 6), 16);
                    i += 4;
                } else text += next;   // \" becomes " and \\ becomes \
                i += 2;
            } else if (ch == '"') {
                break;
            } else {
                text += ch;
                i++;
            }
        }
        text = text.trim();
        if (text.isEmpty()) throw new AIServiceException("The AI reply was empty.");
        return text;
    }

    /** Appends one reply to ai_log.txt with the time, user and feature. */
    public static void log(String username, String feature, String campaignId, String reply) {
        try (PrintWriter out = new PrintWriter(new FileWriter(LOG_FILE, true))) {
            out.println("[" + PlatformClock.timestamp() + "] user=" + username + " feature=" + feature + " campaign=" + campaignId);
            out.println(reply);
            out.println("----");
        } catch (IOException e) {
            System.out.println("Could not write " + LOG_FILE + ": " + e.getMessage());
        }
    }
}
