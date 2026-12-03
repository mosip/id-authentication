package io.mosip.testrig.apirig.auth.testrunner;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.NoSuchAlgorithmException;
import java.security.PublicKey;
import java.security.interfaces.RSAPublicKey;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

import org.apache.log4j.Level;
import org.apache.log4j.Logger;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.testng.TestNG;

import com.nimbusds.jose.jwk.KeyUse;
import com.nimbusds.jose.jwk.RSAKey;

import io.mosip.testrig.apirig.auth.utils.IdAuthConfigManager;
import io.mosip.testrig.apirig.auth.utils.IdAuthenticationUtil;
import io.mosip.testrig.apirig.auth.utils.LocalRunBootstrap;
import io.mosip.testrig.apirig.dataprovider.BiometricDataProvider;
import io.mosip.testrig.apirig.dbaccess.DBManager;
import io.mosip.testrig.apirig.testrunner.BaseTestCase;
import io.mosip.testrig.apirig.testrunner.ExtractResource;
import io.mosip.testrig.apirig.testrunner.HealthChecker;
import io.mosip.testrig.apirig.testrunner.OTPListener;
import io.mosip.testrig.apirig.utils.AdminTestUtil;
import io.mosip.testrig.apirig.utils.AuthTestsUtil;
import io.mosip.testrig.apirig.utils.CertificateGenerationUtil;
import io.mosip.testrig.apirig.utils.CertsUtil;
import io.mosip.testrig.apirig.utils.DependencyResolver;
import io.mosip.testrig.apirig.utils.GlobalConstants;
import io.mosip.testrig.apirig.utils.GlobalMethods;
import io.mosip.testrig.apirig.utils.JWKKeyUtil;
import io.mosip.testrig.apirig.utils.KernelAuthentication;
import io.mosip.testrig.apirig.utils.KeyCloakUserAndAPIKeyGeneration;
import io.mosip.testrig.apirig.utils.KeycloakUserManager;
import io.mosip.testrig.apirig.utils.MispPartnerAndLicenseKeyGeneration;
import io.mosip.testrig.apirig.utils.OutputValidationUtil;
import io.mosip.testrig.apirig.utils.PartnerRegistration;
import io.mosip.testrig.apirig.utils.SkipTestCaseHandler;
import io.mosip.testrig.apirig.utils.Watchdog;

/**
 * Class to initiate mosip api test execution
 * 
 * @author Vignesh
 *
 */
public class MosipTestRunner {
	private static final Logger LOGGER = Logger.getLogger(MosipTestRunner.class);
	private static String cachedPath = null;

	public static String jarUrl = MosipTestRunner.class.getProtectionDomain().getCodeSource().getLocation().getPath();
	public static List<String> languageList = new ArrayList<>();
	public static boolean skipAll = false;

	/**
	 * C Main method to start mosip test execution
	 * 
	 * @param arg
	 */
	public static void main(String[] arg) {
		Watchdog watchdog = null;

		try {
			LOGGER.info("** ------------- API Test Rig Run Started --------------------------------------------- **");

			BaseTestCase.setRunContext(getRunType(), jarUrl);
			ExtractResource.removeOldMosipTestTestResource();
			if (getRunType().equalsIgnoreCase("JAR")) {
				ExtractResource.extractCommonResourceFromJar();
			} else {
				ExtractResource.copyCommonResources();
			}
			AdminTestUtil.init();
			IdAuthConfigManager.init();

			// Read timeout from properties, fallback to 120 if not set which is 2 hours
			// with buffer timing
			String timeoutStr = IdAuthConfigManager.getproperty("watchdogTimeoutMinutes");
			long timeoutMinutes = timeoutStr.isEmpty() ? 120 : Long.parseLong(timeoutStr);

			watchdog = new Watchdog(timeoutMinutes * 60 * 1000L);
			watchdog.start();

			suiteSetup(getRunType());
			SkipTestCaseHandler.loadTestcaseToBeSkippedList("testCaseSkippedList.txt");
			GlobalMethods.setModuleNameAndReCompilePattern(IdAuthConfigManager.getproperty("moduleNamePattern"));
			setLogLevels();

			if (IdAuthConfigManager.isLocalRun()) {
				int exitCode = 0;
				try {
					LocalRunBootstrap.initialize();
					String mdsPurpose = IdAuthConfigManager.getproperty("local.mds.purpose");
					if (mdsPurpose == null || mdsPurpose.isBlank()) {
						mdsPurpose = "Auth";
					}
					LOGGER.info("Local run - generating biometric test data with purpose: " + mdsPurpose);
					BiometricDataProvider.generateBiometricTestData(mdsPurpose);
					applyTestCaseScope();
					startTestRunner();
				} catch (Exception e) {
					exitCode = 1;
					LOGGER.error("Local run failed: " + e.getMessage(), e);
				} finally {
					shutdown(watchdog, exitCode);
				}
				return;
			}

			HealthChecker healthcheck = new HealthChecker();
			healthcheck.setCurrentRunningModule(GlobalConstants.AUTH);
			Thread trigger = new Thread(healthcheck);
			trigger.start();

			KeycloakUserManager.removeUser();
			KeycloakUserManager.createUsers();
			KeycloakUserManager.closeKeycloakInstance();
			AdminTestUtil.getRequiredField();

			BaseTestCase.getLanguageList();
			AdminTestUtil.getLocationData();

			String partnerKeyURL = "";
			String updatedPartnerKeyURL = "";
			String ekycPartnerKeyURL = "";
			String policyTokenPartnerKeyURL = "";
			String policyToken2PartnerKeyURL = "";
			String policyToken3PartnerKeyURL = "";
			String partnerToken2KeyURL = "";
			String randomTokenPartnerKeyURL = "";
			String randomToken2PartnerKeyURL = "";
			String randomToken3PartnerKeyURL = "";

			PartnerRegistration.deleteCertificates();
			CertificateGenerationUtil.getThumbprints();
			AdminTestUtil.createAndPublishPolicy();
			AdminTestUtil.createEditAndPublishPolicy();
			partnerKeyURL = PartnerRegistration.generateAndGetPartnerKeyUrl();
			updatedPartnerKeyURL = PartnerRegistration.generateAndGetUpdatedPartnerKeyUrl();

			IdAuthenticationUtil.createAndPublishPolicyWithPolicyTokenType();
			policyTokenPartnerKeyURL = IdAuthenticationUtil.generateAndGetPolicyTokenPartnerKeyUrl();
			LOGGER.info("policyTokenPartnerKeyURL generated");

			IdAuthenticationUtil.registerSecondPolicyTokenPartner();
			policyToken2PartnerKeyURL = IdAuthenticationUtil.generateAndGetSecondPolicyTokenPartnerKeyUrl();
			LOGGER.info("policyToken2PartnerKeyURL generated");

			partnerToken2KeyURL = IdAuthenticationUtil.generateAndGetPartnerToken2KeyUrl();
			LOGGER.info("partnerToken2KeyURL generated");

			IdAuthenticationUtil.registerThirdPolicyTokenPartner();
			policyToken3PartnerKeyURL = IdAuthenticationUtil.generateAndGetThirdPolicyTokenPartnerKeyUrl();
			LOGGER.info("policyToken3PartnerKeyURL generated");

			IdAuthenticationUtil.createAndPublishPolicyWithRandomTokenType();
			randomTokenPartnerKeyURL = IdAuthenticationUtil.generateAndGetRandomTokenPartnerKeyUrl();
			LOGGER.info("randomTokenPartnerKeyURL generated");

			randomToken2PartnerKeyURL = IdAuthenticationUtil.generateAndGetRandomToken2PartnerKeyUrl();
			LOGGER.info("randomToken2PartnerKeyURL generated");

			randomToken3PartnerKeyURL = IdAuthenticationUtil.generateAndGetRandomToken3PartnerKeyUrl();
			LOGGER.info("randomToken3PartnerKeyURL generated");

			AdminTestUtil.createAndPublishPolicyForKyc();
			ekycPartnerKeyURL = PartnerRegistration.generateAndGetEkycPartnerKeyUrl();

			BiometricDataProvider.generateBiometricTestData("Registration");
			
			applyTestCaseScope();

			if (partnerKeyURL.isEmpty() || ekycPartnerKeyURL.isEmpty())
				LOGGER.error("partnerKeyURL is null");
			else
				startTestRunner();
		} catch (Exception e) {
			LOGGER.error("Exception " + e.getMessage());
			// A local run that fails during start-up, before its own handler above, exits
			// with 1 and skips the env clean-up below. Env runs continue as before.
			if (IdAuthConfigManager.isLocalRun()) {
				LOGGER.error("Local run failed during start-up", e);
				shutdown(watchdog, 1);
				return;
			}
		}

		// Each clean-up step runs on its own, so a failing call (for example a Keycloak
		// 500) does not skip the remaining steps or the System.exit below. Otherwise the
		// HealthChecker thread keeps the JVM, and the pod, running after the report.
		runCleanUpStep("DB clean-up", IdAuthenticationUtil::dbCleanUp);
		runCleanUpStep("Keycloak test user removal", KeycloakUserManager::removeUser);
		runCleanUpStep("Keycloak auth partner user removal",
				() -> KeycloakUserManager.removeKeyCloakUser(PartnerRegistration.partnerId));
		runCleanUpStep("Keycloak eKYC partner user removal",
				() -> KeycloakUserManager.removeKeyCloakUser(PartnerRegistration.ekycPartnerId));
		runCleanUpStep("Keycloak instance close", KeycloakUserManager::closeKeycloakInstance);

		OTPListener.bTerminate = true;
		
		HealthChecker.bTerminate = true;
		
		// Used for generating the test case interdependency JSON file
		//AdminTestUtil.generateTestCaseInterDependencies(getGlobalResourcePath() + "/config/testCaseInterDependency.json");

		// Stop watchdog since task completed successfully
		if (watchdog != null) {
			watchdog.stop();
		}

		System.exit(0);

	}
	
	/**
	 * Runs one post-run clean-up step and logs, instead of throwing, any failure, so the
	 * run always reaches System.exit.
	 */
	private static void runCleanUpStep(String step, Runnable action) {
		try {
			action.run();
		} catch (Exception e) {
			LOGGER.error("Clean-up step failed (" + step + "), continuing: " + e.getMessage());
		}
	}

	/**
	 * Limits the run to testCasesToExecute (plus the testcases they depend on) when
	 * the property is set. Used by both env and local runs.
	 */
	private static void applyTestCaseScope() throws Exception {
		String testCasesToExecuteString = IdAuthConfigManager.getproperty("testCasesToExecute");

		DependencyResolver.loadDependencies(
				getGlobalResourcePath() + "/" + "config/testCaseInterDependency.json");
		if (!testCasesToExecuteString.isBlank()) {
			IdAuthenticationUtil.testCasesInRunScope = DependencyResolver.getDependencies(testCasesToExecuteString);
		}
	}

	private static void shutdown(Watchdog watchdog, int exitCode) {
		OTPListener.bTerminate = true;
		HealthChecker.bTerminate = true;
		if (watchdog != null) {
			watchdog.stop();
		}
		System.exit(exitCode);
	}

	public static void suiteSetup(String runType) {
		if (IdAuthConfigManager.IsDebugEnabled())
			LOGGER.setLevel(Level.ALL);
		else
			LOGGER.info("Test Framework for Mosip api Initialized");
		BaseTestCase.initialize();
		LOGGER.info("Done with BeforeSuite and test case setup! su TEST EXECUTION!\n\n");

		if (!runType.equalsIgnoreCase("JAR")) {
			AuthTestsUtil.removeOldMosipTempTestResource();
		}
		BaseTestCase.currentModule = BaseTestCase.runContext + "auth";
		BaseTestCase.certsForModule = BaseTestCase.runContext + "IDA";

		IdAuthenticationUtil.dbCleanUp();

		AuthTestsUtil.initiateAuthTest();

		if (IdAuthConfigManager.isLocalFlagEnabled("local.skipOtpListener")) {
			LOGGER.info("Local run - skipping the OTP WebSocket listener");
			return;
		}

		BaseTestCase.otpListener = new OTPListener();
		BaseTestCase.otpListener.run();
	}
	
	private static void setLogLevels() {
		AdminTestUtil.setLogLevel();
		OutputValidationUtil.setLogLevel();
		PartnerRegistration.setLogLevel();
		KeyCloakUserAndAPIKeyGeneration.setLogLevel();
		MispPartnerAndLicenseKeyGeneration.setLogLevel();
		JWKKeyUtil.setLogLevel();
		CertsUtil.setLogLevel();
		KernelAuthentication.setLogLevel();
		BaseTestCase.setLogLevel();
		IdAuthenticationUtil.setLogLevel();
		KeycloakUserManager.setLogLevel();
		DBManager.setLogLevel();
		BiometricDataProvider.setLogLevel();
	}

	/**
	 * The method to start mosip testng execution
	 * 
	 * @throws IOException
	 */
	public static void startTestRunner() {
		File homeDir = null;
		String os = System.getProperty("os.name");
		LOGGER.info(os);
		if (getRunType().contains("IDE") || os.toLowerCase().contains("windows")) {
			homeDir = new File(System.getProperty("user.dir") + "/testNgXmlFiles");
			LOGGER.info("IDE :" + homeDir);
		} else {
			File dir = new File(System.getProperty("user.dir"));
			homeDir = new File(dir.getParent() + "/mosip/testNgXmlFiles");
			LOGGER.info("ELSE :" + homeDir);
		}
		File[] files = homeDir.listFiles();
		if (files != null) {
			for (File file : files) {
				TestNG runner = new TestNG();
				List<String> suitefiles = new ArrayList<>();
				if (file.getName().toLowerCase().contains("mastertestsuite")) {
					BaseTestCase.setReportName(GlobalConstants.AUTH);
					suitefiles.add(file.getAbsolutePath());
					runner.setTestSuites(suitefiles);
					// Drops the <test> blocks marked runMode=local on env runs and runMode=env on local runs
					runner.addListener(new RunModeSuiteFilter());
					System.getProperties().setProperty("testng.outpur.dir", "testng-report");
					runner.setOutputDirectory("testng-report");
					runner.run();
				}
			}
		} else {
			LOGGER.error("No files found in directory: " + homeDir);
		}
	}

	public static String getGlobalResourcePath() {
		if (cachedPath != null) {
			return cachedPath;
		}

		String path = null;
		if (getRunType().equalsIgnoreCase("JAR")) {
			path = new File(jarUrl).getParentFile().getAbsolutePath() + "/MosipTestResource/MosipTemporaryTestResource";
		} else if (getRunType().equalsIgnoreCase("IDE")) {
			path = new File(MosipTestRunner.class.getClassLoader().getResource("").getPath()).getAbsolutePath()
					+ "/MosipTestResource/MosipTemporaryTestResource";
			if (path.contains(GlobalConstants.TESTCLASSES))
				path = path.replace(GlobalConstants.TESTCLASSES, "classes");
		}

		if (path != null) {
			cachedPath = path;
			return path;
		} else {
			return "Global Resource File Path Not Found";
		}
	}

	public static String getResourcePath() {
		return getGlobalResourcePath();
	}

	public static String generatePulicKey() {
		String publicKey = null;
		try {
			KeyPairGenerator keyGenerator = KeyPairGenerator.getInstance("RSA");
			keyGenerator.initialize(2048, BaseTestCase.secureRandom);
			final KeyPair keypair = keyGenerator.generateKeyPair();
			publicKey = java.util.Base64.getEncoder().encodeToString(keypair.getPublic().getEncoded());
		} catch (NoSuchAlgorithmException e) {
			LOGGER.error(e.getMessage());
		}
		return publicKey;
	}

	public static KeyPairGenerator keyPairGen = null;

	public static KeyPairGenerator getKeyPairGeneratorInstance() {
		if (keyPairGen != null)
			return keyPairGen;
		try {
			keyPairGen = KeyPairGenerator.getInstance("RSA");
			keyPairGen.initialize(2048);

		} catch (NoSuchAlgorithmException e) {
			LOGGER.error(e.getMessage());
		}

		return keyPairGen;
	}

	public static String generatePublicKeyForMimoto() {

		String vcString = "";
		try {
			KeyPairGenerator keyPairGenerator = getKeyPairGeneratorInstance();
			KeyPair keyPair = keyPairGenerator.generateKeyPair();
			PublicKey publicKey = keyPair.getPublic();
			StringWriter stringWriter = new StringWriter();
			try (JcaPEMWriter pemWriter = new JcaPEMWriter(stringWriter)) {
				pemWriter.writeObject(publicKey);
				pemWriter.flush();
				vcString = stringWriter.toString();
				if (System.getProperty("os.name").toLowerCase().contains("windows")) {
					vcString = vcString.replaceAll("\r\n", "\\\\n");
				} else {
					vcString = vcString.replaceAll("\n", "\\\\n");
				}
			} catch (Exception e) {
				throw e;
			}
		} catch (Exception e) {
			LOGGER.error(e.getMessage());
		}
		return vcString;
	}

	public static String generateJWKPublicKey() {
		try {
			KeyPairGenerator keyGenerator = KeyPairGenerator.getInstance("RSA");
			keyGenerator.initialize(2048, BaseTestCase.secureRandom);
			final KeyPair keypair = keyGenerator.generateKeyPair();
			RSAKey jwk = new RSAKey.Builder((RSAPublicKey) keypair.getPublic()).keyID("RSAKeyID")
					.keyUse(KeyUse.SIGNATURE).privateKey(keypair.getPrivate()).build();

			return jwk.toJSONString();
		} catch (NoSuchAlgorithmException e) {
			LOGGER.error(e.getMessage());
			return null;
		}
	}

	public static Properties getproperty(String path) {
		Properties prop = new Properties();
		FileInputStream inputStream = null;
		try {
			File file = new File(path);
			inputStream = new FileInputStream(file);
			prop.load(inputStream);
		} catch (Exception e) {
			LOGGER.error(GlobalConstants.EXCEPTION_STRING_2 + e.getMessage());
		} finally {
			AdminTestUtil.closeInputStream(inputStream);
		}
		return prop;
	}

	/**
	 * The method will return mode of application started either from jar or eclipse
	 * ide
	 * 
	 * @return
	 */
	public static String getRunType() {
		if (MosipTestRunner.class.getResource("MosipTestRunner.class").getPath().contains(".jar"))
			return "JAR";
		else
			return "IDE";
	}

}
