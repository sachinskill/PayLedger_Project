package com.payledger;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import java.io.File;
import java.nio.file.Files;

@SpringBootApplication
public class PayLedgerApplication {
    public static void main(String[] args) {
        loadEnv();
        SpringApplication.run(PayLedgerApplication.class, args);
    }

    private static void loadEnv() {
        try {
            File file = new File(".env");
            if (file.exists()) {
                Files.lines(file.toPath())
                        .map(String::trim)
                        .filter(line -> !line.isEmpty() && !line.startsWith("#"))
                        .forEach(line -> {
                            int eqIdx = line.indexOf('=');
                            if (eqIdx > 0) {
                                String key = line.substring(0, eqIdx).trim();
                                String val = line.substring(eqIdx + 1).trim();
                                if (val.startsWith("\"") && val.endsWith("\"") && val.length() >= 2) {
                                    val = val.substring(1, val.length() - 1);
                                } else if (val.startsWith("'") && val.endsWith("'") && val.length() >= 2) {
                                    val = val.substring(1, val.length() - 1);
                                }
                                System.setProperty(key, val);
                            }
                        });
            }
        } catch (Exception e) {
            System.err.println("Warning: Failed to load .env file: " + e.getMessage());
        }
    }
}
