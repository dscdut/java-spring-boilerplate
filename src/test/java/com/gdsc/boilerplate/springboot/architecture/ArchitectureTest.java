package com.gdsc.boilerplate.springboot.architecture;

import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static org.assertj.core.api.Assertions.assertThat;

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
    private static final ArchRule ACCESS_LOGIC_DOES_NOT_USE_WEB = noClasses()
        .that()
        .resideInAPackage("..access..")
        .and()
        .resideOutsideOfPackage("..web..")
        .should()
        .dependOnClassesThat()
        .resideInAPackage("..access..web..");

    @Test
    void topLevelPackagesHaveNoCycles() {
        slices()
            .matching(ROOT + ".(*)..")
            .should()
            .beFreeOfCycles()
            .check(productionClasses());
    }

    @Test
    void accessMayOnlyUseAccountContract() {
        noClasses()
            .that()
            .resideInAPackage(ROOT + ".access..")
            .should()
            .dependOnClassesThat(
                resideInAnyPackage(ROOT + ".account..").and(
                    resideOutsideOfPackage(ROOT + ".account.contract..")
                )
            )
            .check(productionClasses());
    }

    @Test
    void webAdaptersBelongUnderTheDomainWebPackage() {
        classes()
            .that()
            .resideInAPackage(ROOT + "..web..")
            .or()
            .areAnnotatedWith(RestController.class)
            .should()
            .resideInAPackage(ROOT + ".*.web..")
            .andShould()
            .resideOutsideOfPackage("..web..web..")
            .check(productionClasses());
    }

    @Test
    void accessBearerAndLoginDoNotDependOnEachOther() {
        JavaClasses classes = productionClasses();
        noClasses()
            .that()
            .resideInAPackage("..access.bearer..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..access.login..")
            .check(classes);
        noClasses()
            .that()
            .resideInAPackage("..access.login..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..access.bearer..")
            .check(classes);
    }

    @Test
    void tokenCodeDoesNotDependOnLoginOrBearer() {
        noClasses()
            .that()
            .resideInAPackage("..access.token..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..access.login..", "..access.bearer..")
            .check(productionClasses());
    }

    @Test
    void accountNeverDependsOnAccess() {
        noClasses()
            .that()
            .resideInAPackage("..account..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage("..access..")
            .check(productionClasses());
    }

    @Test
    void platformDoesNotDependOnFeaturesOrBootstrap() {
        noClasses()
            .that()
            .resideInAPackage("..platform..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage("..account..", "..access..", "..bootstrap..")
            .check(productionClasses());
    }

    @Test
    void featuresAndPlatformDoNotDependOnBootstrap() {
        noClasses()
            .that()
            .resideInAnyPackage("..account..", "..access..", "..platform..")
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
            .dependOnClassesThat()
            .resideInAnyPackage(
                "..account..",
                "..access.login..",
                "..access.error..",
                "..access.token..",
                "..access.web.."
            )
            .check(productionClasses());
    }

    @Test
    void accountApplicationAndModelDoNotDependOnWebSecurityOrHttp() {
        noClasses()
            .that()
            .resideInAnyPackage("..account.application..", "..account.model..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                "..account..web..",
                "..account.error..",
                "..access..",
                "..platform.http..",
                "org.springframework.http..",
                "org.springframework.web..",
                "org.springframework.security.core..",
                "jakarta.servlet.."
            )
            .check(productionClasses());
    }

    @Test
    void modelDoesNotDependOnApplicationOrPersistence() {
        noClasses()
            .that()
            .resideInAPackage("..account.model..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                "..account.application..",
                "..account.persistence..",
                "..account.error..",
                "..account.web.."
            )
            .check(productionClasses());
    }

    @Test
    void accessLogicDoesNotDependOnWeb() {
        ACCESS_LOGIC_DOES_NOT_USE_WEB.check(productionClasses());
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
            "package com.gdsc.boilerplate.springboot.access.bearer;\n" +
                "public final class BoundaryProbe {\n" +
                "  com.gdsc.boilerplate.springboot.access.web.LoginResponse response;\n" +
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
                () -> ACCESS_LOGIC_DOES_NOT_USE_WEB.check(forbiddenProbe),
                AssertionError.class
            );
        assertThat(violation).isNotNull();
        assertThat(violation.getMessage()).contains("BoundaryProbe");

        Path evidence = Path.of(
            "build/reports/architecture-forbidden-probe.txt"
        );
        Files.createDirectories(evidence.getParent());
        Files.writeString(
            evidence,
            "RED: isolated access.bearer -> access.web probe failed the rule as expected.\n" +
                "GREEN: the same rule passes on production classes in accessLogicDoesNotDependOnWeb.\n" +
                violation.getMessage() +
                "\n"
        );
    }

    @Test
    void importsJava25ProductionBytecode() throws Exception {
        Path applicationClass = MAIN_CLASSES.resolve(
            "com/gdsc/boilerplate/springboot/SpringBootBoilerplateApplication.class"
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
