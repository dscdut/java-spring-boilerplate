package com.gdsc.boilerplate.springboot.architecture;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.equivalentTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

import com.gdsc.boilerplate.springboot.iam.application.service.LoginService;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.web.bind.annotation.RestController;

class ArchitectureTest {

    private static final String ROOT = "com.gdsc.boilerplate.springboot";
    private static final Path MAIN_CLASSES = Path.of(
        "build/classes/java/main"
    );
    private static final ArchRule INNER_LAYERS_DO_NOT_USE_ADAPTERS = noClasses()
        .that().resideInAnyPackage(ROOT + ".*.domain..", ROOT + ".*.application..")
        .should().dependOnClassesThat().resideInAnyPackage(
            ROOT + ".*.infrastructure..", ROOT + ".shared.http..",
            "org.springframework.data.jpa..", "org.springframework.web..",
            "org.springframework.http..", "org.springframework.security.core..",
            "org.springframework.security.authentication..", "jakarta.servlet.."
        );
    private static final ArchRule IAM_LOGIC_DOES_NOT_USE_WEB = noClasses()
        .that()
        .resideInAPackage(ROOT + ".iam..")
        .and()
        .resideOutsideOfPackage("..web..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage(ROOT + ".iam.infrastructure.web..");

    @Test
    void topLevelPackagesHaveNoCycles() {
        slices()
            .matching(ROOT + ".(*)..")
            .should()
            .beFreeOfCycles()
            .check(productionClasses());
    }

    @Test
    void webAdaptersBelongUnderContextInfrastructure() {
        classes()
            .that()
            .resideInAPackage(ROOT + "..web..")
            .or()
            .areAnnotatedWith(RestController.class)
            .should()
            .resideInAPackage(ROOT + ".*.infrastructure.web..")
            .andShould()
            .resideOutsideOfPackage("..web..web..")
            .check(productionClasses());
    }

    @Test
    void bearerAndLoginAdaptersDoNotDependOnEachOther() {
        JavaClasses classes = productionClasses();
        noClasses()
            .that()
            .resideInAPackage("..iam.infrastructure.bearer..")
            .should()
            .dependOnClassesThat(
                resideInAnyPackage("..iam.infrastructure.login..")
                    .or(equivalentTo(LoginService.class))
            )
            .check(classes);
        noClasses()
            .that()
            .resideInAPackage("..iam.infrastructure.login..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..iam.infrastructure.bearer..")
            .check(classes);
    }

    @Test
    void tokenCodeDoesNotDependOnLoginOrBearer() {
        noClasses()
            .that()
            .resideInAPackage("..iam.infrastructure.token..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..iam.infrastructure.login..", "..iam.infrastructure.bearer..")
            .check(productionClasses());
    }

    @Test
    void sharedDoesNotDependOnFeaturesOrBootstrap() {
        noClasses()
            .that()
            .resideInAPackage("..shared..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..iam..", "..bootstrap..")
            .check(productionClasses());
    }

    @Test
    void featuresAndSharedDoNotDependOnBootstrap() {
        noClasses()
            .that()
            .resideInAnyPackage("..iam..", "..shared..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..bootstrap..")
            .check(productionClasses());
    }

    @Test
    void bootstrapDoesNotDependOnDomainInternalsOrPolicies() {
        noClasses()
            .that()
            .resideInAPackage("..bootstrap..")
            .should()
            .dependOnClassesThat(
                resideInAnyPackage(ROOT + ".iam..")
                    .and(resideOutsideOfPackage(ROOT + ".iam.infrastructure.bearer.."))
            )
            .check(productionClasses());
    }

    @Test
    void featureCodeBelongsToTheThreeIamLayers() {
        classes().that().resideInAPackage(ROOT + "..")
            .and().resideOutsideOfPackages(ROOT, ROOT + ".bootstrap..", ROOT + ".shared..")
            .and().doNotHaveSimpleName("package-info")
            .should().resideInAnyPackage(
                ROOT + ".iam.domain..", ROOT + ".iam.application..", ROOT + ".iam.infrastructure.."
            ).check(productionClasses());
    }

    @Test
    void domainDoesNotDependOnApplication() {
        noClasses().that().resideInAPackage(ROOT + ".*.domain..")
            .should().dependOnClassesThat().resideInAPackage(ROOT + ".*.application..")
            .check(productionClasses());
    }

    @Test
    void innerLayersDoNotDependOnAdapters() {
        INNER_LAYERS_DO_NOT_USE_ADAPTERS.check(productionClasses());
    }

    @Test
    void iamLogicDoesNotDependOnWeb() {
        IAM_LOGIC_DOES_NOT_USE_WEB.check(productionClasses());
    }

    @Test
    void rulesRejectAnIsolatedForbiddenDependency(@TempDir Path probe)
        throws Exception {
        var compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).isNotNull();

        Path source = probe.resolve("source/BoundaryProbe.java");
        Path classes = probe.resolve("classes");
        Files.createDirectories(source.getParent());
        Files.createDirectories(classes);
        Files.writeString(
            source,
            "package com.gdsc.boilerplate.springboot.iam.application;\n" +
                "public final class BoundaryProbe {\n" +
                "  com.gdsc.boilerplate.springboot.iam.infrastructure.token.JwtTokens tokens;\n" +
                "}\n"
        );
        int compileResult = compiler.run(
            null,
            null,
            null,
            "-classpath",
            MAIN_CLASSES.toString(),
            "-d",
            classes.toString(),
            source.toString()
        );
        assertThat(compileResult).isZero();

        JavaClasses forbiddenProbe = new ClassFileImporter().importPath(classes);
        AssertionError violation = org.assertj.core.api.Assertions
            .catchThrowableOfType(
                () -> INNER_LAYERS_DO_NOT_USE_ADAPTERS.check(forbiddenProbe),
                AssertionError.class
            );
        assertThat(violation).isNotNull();
        assertThat(violation.getMessage()).contains("BoundaryProbe", "JwtTokens");

        Path evidence = Path.of(
            "build/reports/architecture-forbidden-probe.txt"
        );
        Files.createDirectories(evidence.getParent());
        Files.writeString(
            evidence,
            "RED: isolated application -> infrastructure probe failed the rule as expected.\n" +
                "GREEN: production classes are checked by innerLayersDoNotDependOnAdapters.\n" +
                violation.getMessage() +
                "\n"
        );
    }

    @Test
    void importsJava25ProductionBytecode() throws Exception {
        Path applicationClass = MAIN_CLASSES.resolve(
            "com/gdsc/boilerplate/springboot/Application.class"
        );
        byte[] bytes = Files.readAllBytes(applicationClass);
        int majorVersion = ((bytes[6] & 0xff) << 8) | (bytes[7] & 0xff);

        assertThat(majorVersion).isEqualTo(69);
        assertThat(productionClasses().size()).isPositive();
    }

    private static JavaClasses productionClasses() {
        return new ClassFileImporter().importPath(MAIN_CLASSES);
    }
}
