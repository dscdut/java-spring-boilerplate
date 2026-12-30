package com.gdsc.boilerplate.springboot.architecture;

import static com.tngtech.archunit.base.DescribedPredicate.not;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.assignableTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.equivalentTo;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideInAnyPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackage;
import static com.tngtech.archunit.core.domain.JavaClass.Predicates.resideOutsideOfPackages;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes;
import static com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses;
import static com.tngtech.archunit.library.dependencies.SlicesRuleDefinition.slices;
import static com.tngtech.archunit.library.modules.syntax.ModuleRuleDefinition.modules;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import com.gdsc.boilerplate.springboot.Application;
import com.gdsc.boilerplate.springboot.iam.application.api.AccountLookupFixture;
import com.gdsc.boilerplate.springboot.iam.application.dto.AccountView;
import com.gdsc.boilerplate.springboot.iam.application.service.LoginService;
import com.gdsc.boilerplate.springboot.iam.application.usecase.LoginUseCase;
import com.gdsc.boilerplate.springboot.iam.infrastructure.web.WebBypassFixture;
import com.gdsc.boilerplate.springboot.payment.application.PaymentModuleFixture;
import com.tngtech.archunit.base.DescribedPredicate;
import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.importer.ClassFileImporter;
import com.tngtech.archunit.lang.ArchRule;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.data.repository.Repository;
import org.springframework.modulith.core.ApplicationModules;
import org.springframework.modulith.docs.Documenter;
import org.springframework.web.bind.annotation.RestController;

class ArchitectureTest {

    private static final String ROOT = Application.class.getPackageName();
    private static final Path MAIN_CLASSES = Path.of("build/classes/java/main");

    private static final DescribedPredicate<JavaClass> FEATURE_CLASSES =
        resideInAnyPackage(ROOT + ".*..")
            .and(resideOutsideOfPackages(ROOT + ".bootstrap..", ROOT + ".shared.."));

    private static final ArchRule FEATURE_LAYOUT =
        classes()
            .that(FEATURE_CLASSES)
            .and()
            .doNotHaveSimpleName("package-info")
            .should()
            .resideInAnyPackage(
                ROOT + ".*.domain..",
                ROOT + ".*.application..",
                ROOT + ".*.infrastructure.."
            );

    private static final ArchRule SERVICE_LOCATION =
        classes()
            .that(FEATURE_CLASSES)
            .and()
            .haveSimpleNameEndingWith("Service")
            .should()
            .resideInAPackage(ROOT + ".*.application.service..");

    private static final ArchRule MODULE_ACCESS =
        modules()
            .definedByPackages(ROOT + ".(*)..")
            .should()
            .onlyDependOnEachOtherThroughClassesThat()
            .resideInAnyPackage(ROOT + ".*.application.api..", ROOT + ".shared..")
            .ignoreDependency(
                resideInAnyPackage(ROOT + ".bootstrap.."),
                resideInAnyPackage(ROOT + ".*.infrastructure..")
            );

    private static final DescribedPredicate<JavaClass> PERSISTENCE_REPOSITORIES =
        resideInAnyPackage(ROOT + ".*.infrastructure.persistence..")
            .and(assignableTo(Repository.class));

    private static final ArchRule INNER_LAYERS_DO_NOT_USE_ADAPTERS =
        noClasses()
            .that()
            .resideInAnyPackage(ROOT + ".*.domain..", ROOT + ".*.application..")
            .should()
            .dependOnClassesThat(
                resideInAnyPackage(
                    ROOT + ".*.infrastructure..",
                    ROOT + ".shared.http..",
                    "org.springframework.web..",
                    "org.springframework.http..",
                    "org.springframework.security.core..",
                    "org.springframework.security.authentication..",
                    "jakarta.servlet.."
                )
                    .and(not(PERSISTENCE_REPOSITORIES))
            );

    private static final ArchRule FEATURE_LOGIC_DOES_NOT_USE_WEB =
        noClasses()
            .that(FEATURE_CLASSES)
            .and()
            .resideOutsideOfPackage("..web..")
            .should()
            .dependOnClassesThat()
            .resideInAPackage(ROOT + ".*.infrastructure.web..");

    private static final ArchRule WEB_DOES_NOT_BYPASS_USE_CASES =
        noClasses()
            .that()
            .resideInAPackage(ROOT + ".*.infrastructure.web..")
            .should()
            .dependOnClassesThat(
                resideInAnyPackage(
                    ROOT + ".*.application.service..",
                    ROOT + ".*.infrastructure.persistence.."
                ).or(assignableTo(Repository.class))
            );

    @Test
    void businessModulesRespectTheirPublicInterfaces() {
        var modules = ApplicationModules.of(
            Application.class,
            resideInAnyPackage(ROOT + ".bootstrap..")
        );
        assertThat(modules.getModuleByType(LoginService.class)).isPresent();
        modules.verify();
        new Documenter(modules).writeModulesAsPlantUml();
    }

    @Test
    void topLevelPackagesHaveNoCycles() {
        slices().matching(ROOT + ".(*)..").should().beFreeOfCycles().check(productionClasses());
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
    void webAdaptersDoNotBypassUseCases() {
        WEB_DOES_NOT_BYPASS_USE_CASES.check(productionClasses());
    }

    @Test
    void webRuleRejectsDirectServiceAndRepositoryDependencies() {
        JavaClasses fixture = new ClassFileImporter().importClasses(WebBypassFixture.class);
        assertThatThrownBy(() -> WEB_DOES_NOT_BYPASS_USE_CASES.check(fixture))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("LoginService")
            .hasMessageContaining("UserRepository");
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
                    .or(equivalentTo(LoginUseCase.class))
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
            .resideInAPackage(ROOT + ".shared..")
            .should()
            .dependOnClassesThat(FEATURE_CLASSES.or(resideInAnyPackage(ROOT + ".bootstrap..")))
            .check(productionClasses());
    }

    @Test
    void featuresAndSharedDoNotDependOnBootstrap() {
        noClasses()
            .that(FEATURE_CLASSES.or(resideInAnyPackage(ROOT + ".shared..")))
            .should()
            .dependOnClassesThat()
            .resideInAPackage(ROOT + ".bootstrap..")
            .check(productionClasses());
    }

    @Test
    void bootstrapOnlyUsesIamsBearerAdapter() {
        noClasses()
            .that()
            .resideInAPackage(ROOT + ".bootstrap..")
            .should()
            .dependOnClassesThat(
                resideInAnyPackage(ROOT + ".iam..")
                    .and(resideOutsideOfPackage(ROOT + ".iam.infrastructure.bearer.."))
            )
            .check(productionClasses());
    }

    @Test
    void featuresUseTheStandardLayoutAndEachOthersPublishedApi() {
        JavaClasses classes = productionClasses();
        FEATURE_LAYOUT.check(classes);
        SERVICE_LOCATION.check(classes);
        MODULE_ACCESS.check(classes);
    }

    @Test
    void domainDoesNotDependOnApplication() {
        noClasses()
            .that()
            .resideInAPackage(ROOT + ".*.domain..")
            .should()
            .dependOnClassesThat()
            .resideInAnyPackage(
                ROOT + ".*.application..",
                ROOT + ".*.infrastructure..",
                "org.springframework.data.jpa.."
            )
            .check(productionClasses());
    }

    @Test
    void innerLayersDoNotDependOnAdapters() {
        INNER_LAYERS_DO_NOT_USE_ADAPTERS.check(productionClasses());
    }

    @Test
    void featureLogicDoesNotDependOnWeb() {
        FEATURE_LOGIC_DOES_NOT_USE_WEB.check(productionClasses());
    }

    @Test
    void serviceRuleRejectsAServiceOutsideTheServicePackage() {
        var fixture =
            new ClassFileImporter().importClasses(PaymentModuleFixture.MisplacedService.class);
        assertThatThrownBy(() -> SERVICE_LOCATION.check(fixture))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("MisplacedService");
    }

    @Test
    void siblingModuleCanUsePublishedApi() {
        JavaClasses fixture =
            new ClassFileImporter()
                .importClasses(
                    PaymentModuleFixture.PublicApiCaller.class,
                    AccountLookupFixture.class
                );
        FEATURE_LAYOUT.check(fixture);
        INNER_LAYERS_DO_NOT_USE_ADAPTERS.check(fixture);
        MODULE_ACCESS.check(fixture);
    }

    @Test
    void siblingModuleCannotImportAnotherModulesInternalDto() {
        JavaClasses fixture =
            new ClassFileImporter()
                .importClasses(PaymentModuleFixture.InternalDtoCaller.class, AccountView.class);
        assertThatThrownBy(() -> MODULE_ACCESS.check(fixture))
            .isInstanceOf(AssertionError.class)
            .hasMessageContaining("InternalDtoCaller")
            .hasMessageContaining("AccountView");
    }

    @Test
    void rulesRejectAnIsolatedForbiddenDependency(
        @TempDir
        Path probe
    ) throws IOException {
        var compiler = ToolProvider.getSystemJavaCompiler();
        assertThat(compiler).isNotNull();

        Path sources = Files.createDirectories(probe.resolve("source"));
        Path source = sources.resolve("BoundaryProbe.java");
        Path classes = Files.createDirectories(probe.resolve("classes"));
        String probeSource = """
            package com.gdsc.boilerplate.springboot.payment.application;

            import com.gdsc.boilerplate.springboot.iam.infrastructure.persistence.LoginCredentials;
            import com.gdsc.boilerplate.springboot.iam.infrastructure.token.JwtTokens;

            public final class BoundaryProbe {
                JwtTokens tokens;
                LoginCredentials credentials;
            }
            """;
        Files.writeString(source, probeSource);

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
        AssertionError violation = catchThrowableOfType(
            AssertionError.class,
            () -> INNER_LAYERS_DO_NOT_USE_ADAPTERS.check(forbiddenProbe)
        );
        assertThat(violation).isNotNull();
        assertThat(violation.getMessage())
            .contains("BoundaryProbe", "JwtTokens", "LoginCredentials");

        Path reports = Files.createDirectories(Path.of("build/reports"));
        Path evidence = reports.resolve("architecture-forbidden-probe.txt");
        Files.writeString(
            evidence,
            "RED: isolated application -> infrastructure probe failed the rule as expected.\n"
                + "GREEN: production classes are checked by innerLayersDoNotDependOnAdapters.\n"
                + violation.getMessage()
                + "\n"
        );
    }

    @Test
    void importsJava25ProductionBytecode() throws IOException {
        Path applicationClass =
            MAIN_CLASSES.resolve("com/gdsc/boilerplate/springboot/Application.class");
        byte[] bytes = Files.readAllBytes(applicationClass);
        int majorVersion = ((bytes[6] & 0xff) << 8) | (bytes[7] & 0xff);

        assertThat(majorVersion).isEqualTo(69);
        assertThat(productionClasses().size()).isPositive();
    }

    private static JavaClasses productionClasses() {
        return new ClassFileImporter().importPath(MAIN_CLASSES);
    }
}
