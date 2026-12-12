package dev.albertmanukyan.monitoring;

import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.Architectures.layeredArchitecture;

import com.tngtech.archunit.core.importer.ImportOption;
import com.tngtech.archunit.junit.AnalyzeClasses;
import com.tngtech.archunit.junit.ArchTest;
import com.tngtech.archunit.lang.ArchRule;
import com.tngtech.archunit.library.GeneralCodingRules;

@AnalyzeClasses(packages = "dev.albertmanukyan.monitoring", importOptions = ImportOption.DoNotIncludeTests.class)
class ArchitectureTest {

	private static final String CONTROLLER_LAYER = "Controller";
	private static final String SERVICE_LAYER = "Service";
	private static final String REPOSITORY_LAYER = "Repository";

	private static final String CONTROLLER_PACKAGE = "..controller..";
	private static final String SERVICE_PACKAGE = "..service..";
	private static final String REPOSITORY_PACKAGE = "..repository..";
	private static final String MAPPER_PACKAGE = "..mapper..";
	private static final String MODEL_PACKAGE = "..model..";

	@ArchTest
	private static final ArchRule layers_dependOnlyDownwards = layeredArchitecture()
			.consideringOnlyDependenciesInLayers()
			.layer(CONTROLLER_LAYER).definedBy(CONTROLLER_PACKAGE)
			.layer(SERVICE_LAYER).definedBy(SERVICE_PACKAGE)
			.layer(REPOSITORY_LAYER).definedBy(REPOSITORY_PACKAGE)
			.whereLayer(CONTROLLER_LAYER).mayNotBeAccessedByAnyLayer()
			.whereLayer(SERVICE_LAYER).mayOnlyBeAccessedByLayers(CONTROLLER_LAYER)
			.whereLayer(REPOSITORY_LAYER).mayOnlyBeAccessedByLayers(SERVICE_LAYER);

	@ArchTest
	private static final ArchRule controllers_doNotUseEntities = noClasses()
			.that().resideInAPackage(CONTROLLER_PACKAGE)
			.should().dependOnClassesThat().resideInAPackage(MODEL_PACKAGE);

	@ArchTest
	private static final ArchRule mappers_usedOnlyByServices = classes()
			.that().resideInAPackage(MAPPER_PACKAGE)
			.should().onlyBeAccessed().byAnyPackage(SERVICE_PACKAGE, MAPPER_PACKAGE);

	@ArchTest
	private static final ArchRule noFieldInjection = GeneralCodingRules.NO_CLASSES_SHOULD_USE_FIELD_INJECTION;

}
