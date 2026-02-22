import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class Main {
    private static final String BASE_PATH = "E:\\gateway\\";
    private static final String[] SOURCE_DIRS = {
            "RTGSADVICES", "RTGSPAYMENTS", "RTGSREPLIES", "RTGSSTATEMENTS"
    };

    public static void main(String[] args) {
        System.out.println("Starting RTGS File Processing V2...");

        try {
            // Create all required folders
            createFolders();

            // Process each source directory
            for (String dirName : SOURCE_DIRS) {
                processDirectory(BASE_PATH + dirName);
            }

            System.out.println("Processing completed successfully!");
        } catch (Exception e) {
            System.err.println("Error in processing: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static void createFolders() throws IOException {
        System.out.println("Creating required folders...");

        // Create main message type folders
        String[] folders = {
                "pacs.008","pacs.009" ,"pacs.004", "camt.054", "pacs.002",
                "camt.059", "camt.052", "camt.053", "other"
        };

        for (String folder : folders) {
            Path path = Paths.get(BASE_PATH + folder);
            if (!Files.exists(path)) {
                Files.createDirectories(path);
                System.out.println("Created folder: " + folder);
            }
        }

        // Create special camt.054 subfolders
        Path dbitPath = Paths.get(BASE_PATH + "camt.054_DBIT");
        Path crdtPath = Paths.get(BASE_PATH + "camt.054_CRDT");

        if (!Files.exists(dbitPath)) {
            Files.createDirectories(dbitPath);
            System.out.println("Created folder: camt.054_DBIT");
        }

        if (!Files.exists(crdtPath)) {
            Files.createDirectories(crdtPath);
            System.out.println("Created folder: camt.054_CRDT");
        }
    }

    private static void processDirectory(String directoryPath) throws IOException {
        System.out.println("Processing directory: " + directoryPath);

        Path dir = Paths.get(directoryPath);
        if (!Files.exists(dir) || !Files.isDirectory(dir)) {
            System.err.println("Directory not found: " + directoryPath);
            return;
        }

        try (DirectoryStream<Path> stream = Files.newDirectoryStream(dir)) {
            for (Path filePath : stream) {
                if (Files.isRegularFile(filePath)) {
                    processFile(filePath);
                }
            }
        }
    }

    private static void processFile(Path filePath) {
        try {
            String originalFileName = filePath.getFileName().toString();
            String newFileName = originalFileName;

            // Remove .red extension if present
            if (originalFileName.endsWith(".xml.red")) {
                newFileName = originalFileName.substring(0, originalFileName.length() - 4);
                System.out.println("Renaming: " + originalFileName + " -> " + newFileName);
            }

            // Read file content
            String content = Files.readString(filePath);

            // Convert ALL dates to 2026-01-30
            content = replaceAllDates(content);

            // Determine target folder
            String targetFolder = getTargetFolder(content, newFileName);

            // Write to target folder
            Path targetPath = Paths.get(BASE_PATH + targetFolder, newFileName);
            Files.write(targetPath, content.getBytes());

            System.out.println("Saved: " + newFileName + " -> " + targetFolder);

        } catch (IOException e) {
            System.err.println("Error processing file " + filePath + ": " + e.getMessage());
        }
    }

    private static String replaceAllDates(String content) {
        // This regex will replace ANY date in YYYY-MM-DD format with 2026-01-30
        // It handles both standalone dates and dates in datetime strings
        return content.replaceAll("\\d{4}-\\d{2}-\\d{2}", "2026-02-02");
    }

    private static String getTargetFolder(String content, String fileName) {
        // Map of message types to folders
        Map<String, String> messageTypeMap = new HashMap<>();
        messageTypeMap.put("pacs.008", "pacs.008");
        messageTypeMap.put("pacs.009", "pacs.009");
        messageTypeMap.put("pacs.004", "pacs.004");
        messageTypeMap.put("pacs.002", "pacs.002");
        messageTypeMap.put("camt.059", "camt.059");
        messageTypeMap.put("camt.052", "camt.052");
        messageTypeMap.put("camt.053", "camt.053");
        messageTypeMap.put("admi.004", "other");

        // Try to extract message type
        String messageType = extractMessageType(content);

        if (messageType != null) {
            // Special handling for camt.054
            if (messageType.equals("camt.054")) {
                return getCamt054Subfolder(content);
            }

            // Check if it's in our map
            if (messageTypeMap.containsKey(messageType)) {
                return messageTypeMap.get(messageType);
            }
        }

        // Default to "other" folder
        System.out.println("Unknown message type in file: " + fileName + ", moving to 'other' folder");
        return "other";
    }

    private static String extractMessageType(String content) {
        // Try different patterns to extract message type

        // Pattern 1: <MessageIdentifier>
        Pattern pattern1 = Pattern.compile("<MessageIdentifier>(.*?)</MessageIdentifier>");
        Matcher matcher = pattern1.matcher(content);
        if (matcher.find()) {
            return getBaseMessageType(matcher.group(1));
        }

        // Pattern 2: <MsgDefIdr>
        Pattern pattern2 = Pattern.compile("<MsgDefIdr>(.*?)</MsgDefIdr>");
        matcher = pattern2.matcher(content);
        if (matcher.find()) {
            return getBaseMessageType(matcher.group(1));
        }

        // Pattern 3: Document xmlns
        Pattern pattern3 = Pattern.compile("Document xmlns=.*?:(.*?)\\.001");
        matcher = pattern3.matcher(content);
        if (matcher.find()) {
            return getBaseMessageType(matcher.group(1));
        }

        return null;
    }

    private static String getBaseMessageType(String fullType) {
        // Extract base type (e.g., "pacs.008.001.08" -> "pacs.008")
        fullType = fullType.trim().toLowerCase();
        String[] parts = fullType.split("\\.");
        if (parts.length >= 2) {
            return parts[0] + "." + parts[1];
        }
        return fullType;
    }

    private static String getCamt054Subfolder(String content) {
        // Check for DBIT or CRDT in camt.054 files
        if (content.contains("<CdtDbtInd>DBIT</CdtDbtInd>")) {
            return "camt.054_DBIT";
        } else if (content.contains("<CdtDbtInd>CRDT</CdtDbtInd>")) {
            return "camt.054_CRDT";
        }
        return "camt.054";
    }
}