package md.eduincluziv.architecture;

import com.tngtech.archunit.core.domain.JavaClass;
import com.tngtech.archunit.core.domain.JavaClasses;
import com.tngtech.archunit.core.domain.JavaModifier;
import jakarta.persistence.Embeddable;
import jakarta.persistence.Entity;
import jakarta.persistence.MappedSuperclass;
import java.io.File;
import java.lang.reflect.Field;
import java.lang.reflect.GenericArrayType;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.RecordComponent;
import java.lang.reflect.Type;
import java.lang.reflect.TypeVariable;
import java.lang.reflect.WildcardType;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

final class PublicApiBoundaryScanner {
    private PublicApiBoundaryScanner() {
    }

    static List<ArchitectureViolation> scan(JavaClasses classes) {
        List<ArchitectureViolation> violations = new ArrayList<>();
        for (JavaClass contract : classes) {
            String owner = ArchitecturePackages.moduleOf(contract);
            if (!ArchitecturePackages.isBusinessModule(owner)
                    || (!ArchitecturePackages.isPublicContract(contract.getPackageName(), owner)
                    && !ArchitecturePackages.isPublicEvent(contract.getName(), contract.getPackageName(), owner))
                    || !contract.getModifiers().contains(JavaModifier.PUBLIC)) {
                continue;
            }
            try {
                Class<?> contractType = Class.forName(contract.getName(), false,
                        Thread.currentThread().getContextClassLoader());
                inspectContract(contractType, owner, violations, new HashSet<>());
            } catch (ClassNotFoundException | LinkageError exception) {
                violations.add(ArchitectureViolationFactory.dependency(
                        "ARCH-04",
                        contract.getName(),
                        "<unloadable-public-contract>",
                        "Public API type cannot be inspected transitively: " + exception.getClass().getSimpleName(),
                        ArchitecturePackages.evidencePath(contract.getName()) + " (reflection load failed)",
                        owner,
                        owner));
            }
        }
        return distinct(violations);
    }

    private static void inspectContract(
            Class<?> contract,
            String owner,
            List<ArchitectureViolation> violations,
            Set<Class<?>> inspected) {
        if (!inspected.add(contract) || contract.isEnum()) return;

        for (Method method : contract.getMethods()) {
            if (!Modifier.isPublic(method.getModifiers())) continue;
            String member = method.toGenericString();
            inspectType(method.getGenericReturnType(), member + " return", owner, contract, violations, inspected);
            for (int index = 0; index < method.getGenericParameterTypes().length; index++) {
                inspectType(method.getGenericParameterTypes()[index],
                        member + " parameter " + index, owner, contract, violations, inspected);
            }
        }

        for (java.lang.reflect.Constructor<?> constructor : contract.getConstructors()) {
            for (int index = 0; index < constructor.getGenericParameterTypes().length; index++) {
                inspectType(constructor.getGenericParameterTypes()[index],
                        constructor.toGenericString() + " parameter " + index,
                        owner,
                        contract,
                        violations,
                        inspected);
            }
        }

        for (Field field : contract.getDeclaredFields()) {
            if (Modifier.isPublic(field.getModifiers()) && !Modifier.isStatic(field.getModifiers())) {
                inspectType(field.getGenericType(), field.toGenericString(), owner, contract, violations, inspected);
            }
        }

        if (contract.isRecord()) {
            for (RecordComponent component : contract.getRecordComponents()) {
                inspectType(component.getGenericType(),
                        contract.getName() + " record component " + component.getName(),
                        owner,
                        contract,
                        violations,
                        inspected);
            }
        }
    }

    private static void inspectType(
            Type type,
            String member,
            String owner,
            Class<?> contract,
            List<ArchitectureViolation> violations,
            Set<Class<?>> inspected) {
        if (type instanceof Class<?> classType) {
            inspectClass(classType, member, owner, contract, violations, inspected);
        } else if (type instanceof ParameterizedType parameterizedType) {
            inspectType(parameterizedType.getRawType(), member, owner, contract, violations, inspected);
            for (Type argument : parameterizedType.getActualTypeArguments()) {
                inspectType(argument, member + " generic argument", owner, contract, violations, inspected);
            }
        } else if (type instanceof GenericArrayType genericArrayType) {
            inspectType(genericArrayType.getGenericComponentType(), member + " array element", owner,
                    contract, violations, inspected);
        } else if (type instanceof WildcardType wildcardType) {
            for (Type upperBound : wildcardType.getUpperBounds()) {
                inspectType(upperBound, member + " wildcard upper bound", owner, contract, violations, inspected);
            }
            for (Type lowerBound : wildcardType.getLowerBounds()) {
                inspectType(lowerBound, member + " wildcard lower bound", owner, contract, violations, inspected);
            }
        } else if (type instanceof TypeVariable<?> typeVariable) {
            for (Type bound : typeVariable.getBounds()) {
                inspectType(bound, member + " type bound", owner, contract, violations, inspected);
            }
        }
    }

    private static void inspectClass(
            Class<?> type,
            String member,
            String owner,
            Class<?> contract,
            List<ArchitectureViolation> violations,
            Set<Class<?>> inspected) {
        if (type.isArray()) {
            inspectClass(type.getComponentType(), member + " array element", owner, contract, violations, inspected);
            return;
        }
        if (type.isPrimitive()) return;

        String target = type.getName();
        String targetModule = ArchitecturePackages.moduleOf(type.getPackageName());
        String ruleId = isJpaMapped(type) ? "ARCH-03" : "ARCH-04";
        String problem = publicTypeProblem(type, member, owner);
        if (problem != null) {
            violations.add(ArchitectureViolationFactory.dependency(
                    ruleId,
                    contract.getName(),
                    target,
                    problem,
                    "Public signature: " + member,
                    owner,
                    targetModule == null ? owner : targetModule));
            return;
        }
        if (target.startsWith("java.")) return;

        if (targetModule != null
                && (ArchitecturePackages.isPublicContract(type.getPackageName(), targetModule)
                || ArchitecturePackages.isPublicEvent(type.getName(), type.getPackageName(), targetModule))) {
            inspectContract(type, owner, violations, inspected);
        }
    }

    private static String publicTypeProblem(Class<?> type, String member, String owner) {
        if (isJpaMapped(type)) return "Public API exposes persistence entity or mapped persistence type";
        String name = type.getName();
        if (name.startsWith("org.springframework.data.repository.")
                || name.startsWith("org.springframework.data.domain.Page")
                || name.startsWith("org.springframework.data.domain.Pageable")
                || name.startsWith("org.springframework.data.domain.Slice")
                || name.equals("jakarta.persistence.EntityManager")
                || name.startsWith("org.hibernate.proxy.")
                || name.startsWith("org.hibernate.collection.")) {
            return "Public API exposes Spring Data, EntityManager, or lazy persistence infrastructure";
        }
        if (type == File.class || type == Path.class || name.startsWith("java.nio.file.FileSystem")) {
            return "Public API exposes a private filesystem path or handle";
        }
        if (name.matches("(?i).*(PasswordHash|MfaCredential|MfaRecoveryCode|Secret|Credential|AuthenticatedUser|UserAccount).*")) {
            return "Public API exposes a credential-bearing or trusted internal account type";
        }
        if (member.matches("(?is).*(storage|privateFile|filesystem|storageKey|path)\\w*.*")
                && (type == String.class || type == Path.class || type == File.class)) {
            return "Public API exposes a storage path or opaque private-storage key";
        }
        if (ArchitecturePackages.APPROVED_SHARED_CONTRACT_TYPES.contains(name)) return null;

        String module = ArchitecturePackages.moduleOf(type.getPackageName());
        if (module != null && !ArchitecturePackages.isPublicContract(type.getPackageName(), module)) {
            return module.equals(owner)
                    ? "Public module API exposes an owner-internal type"
                    : "Public module API exposes another module's internal type";
        }
        if (name.startsWith("org.springframework.security.core.Authentication")
                || name.startsWith("org.springframework.security.core.userdetails.UserDetails")) {
            return "Public API exposes a framework authentication or credential-bearing principal type";
        }
        return null;
    }

    private static boolean isJpaMapped(Class<?> type) {
        return type.isAnnotationPresent(Entity.class)
                || type.isAnnotationPresent(Embeddable.class)
                || type.isAnnotationPresent(MappedSuperclass.class);
    }

    private static List<ArchitectureViolation> distinct(List<ArchitectureViolation> violations) {
        return violations.stream().collect(java.util.stream.Collectors.toMap(
                ArchitectureViolation::id,
                violation -> violation,
                (first, ignored) -> first,
                java.util.LinkedHashMap::new)).values().stream().toList();
    }
}
