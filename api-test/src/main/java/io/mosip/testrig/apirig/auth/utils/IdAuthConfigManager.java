package io.mosip.testrig.apirig.auth.utils;

import java.util.HashMap;
import java.util.Map;
import java.util.Properties;

import org.apache.log4j.Level;
import org.apache.log4j.Logger;

import io.mosip.testrig.apirig.auth.testrunner.MosipTestRunner;
import io.mosip.testrig.apirig.testrunner.BaseTestCase;
import io.mosip.testrig.apirig.utils.ConfigManager;

public class IdAuthConfigManager extends ConfigManager{
	private static final Logger LOGGER = Logger.getLogger(IdAuthConfigManager.class);

	public static final String LOCAL_RUN_KEY = "localRun";

	private static final String IDA_PROPERTIES = "/config/Ida.properties";
	private static final String IDA_LOCAL_PROPERTIES = "/config/Ida-local.properties";

	public static void init() {
		Logger configManagerLogger = Logger.getLogger(ConfigManager.class);
		configManagerLogger.setLevel(Level.WARN);

		Map<String, Object> moduleSpecificPropertiesMap = new HashMap<>();
		// Load scope specific properties
		loadInto(moduleSpecificPropertiesMap, IDA_PROPERTIES);

		// Resolve the run mode once (system property, then environment variable, then
		// Ida.properties) and store it, so isLocalRun() always returns the same decision.
		boolean localRun = isLocalRunRequested(moduleSpecificPropertiesMap);
		if (localRun) {
			loadInto(moduleSpecificPropertiesMap, IDA_LOCAL_PROPERTIES);
			LOGGER.info("LOCAL RUN MODE ENABLED - overlaid " + IDA_LOCAL_PROPERTIES);
			makeCertDirNameFilesystemSafe();
		}
		// Set after the overlay, so a localRun key in Ida-local.properties cannot change it.
		moduleSpecificPropertiesMap.put(LOCAL_RUN_KEY, localRun ? "yes" : "no");

		// Add module specific properties as well.
		init(moduleSpecificPropertiesMap);
		// ConfigManager.init lets an environment variable override any key, so store the
		// resolved run mode again: -DlocalRun wins over a localRun environment variable.
		propertiesMap.put(LOCAL_RUN_KEY, localRun ? "yes" : "no");
	}

	private static void makeCertDirNameFilesystemSafe() {
		String current = BaseTestCase.domain;
		if (current == null) {
			return;
		}
		String safe = current.replaceFirst("^https?://", "").replace(":", "_").replaceAll("/+$", "");
		if (!safe.equals(current)) {
			LOGGER.info("Local run - certs directory key '" + current + "' -> '" + safe + "'");
			BaseTestCase.domain = safe;
		}
	}

	private static void loadInto(Map<String, Object> target, String relativePath) {
		try {
			Properties props = getproperties(MosipTestRunner.getGlobalResourcePath() + relativePath);
			for (String key : props.stringPropertyNames()) {
				target.put(key, props.getProperty(key));
			}
		} catch (Exception e) {
			LOGGER.error("Failed to load " + relativePath + " : " + e.getMessage());
		}
	}

	private static boolean isLocalRunRequested(Map<String, Object> props) {
		String value = System.getProperty(LOCAL_RUN_KEY);
		if (value == null || value.isBlank()) {
			value = System.getenv(LOCAL_RUN_KEY);
		}
		if (value == null || value.isBlank()) {
			Object fromFile = props.get(LOCAL_RUN_KEY);
			value = fromFile == null ? null : fromFile.toString();
		}
		return isEnabled(value);
	}

	// Returns the run mode that init() resolved and stored.
	public static boolean isLocalRun() {
		return isEnabled(getproperty(LOCAL_RUN_KEY));
	}

	private static boolean isEnabled(String value) {
		return value != null && (value.equalsIgnoreCase("yes") || value.equalsIgnoreCase("true"));
	}

	public static boolean isLocalFlagEnabled(String key) {
		return isLocalRun() && isEnabled(getproperty(key));
	}
}
