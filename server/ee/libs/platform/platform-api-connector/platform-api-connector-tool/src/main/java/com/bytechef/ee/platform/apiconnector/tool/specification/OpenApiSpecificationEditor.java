/*
 * Copyright 2025 ByteChef
 *
 * Licensed under the ByteChef Enterprise license (the "Enterprise License");
 * you may not use this file except in compliance with the Enterprise License.
 */

package com.bytechef.ee.platform.apiconnector.tool.specification;

import com.bytechef.commons.util.CollectionUtils;
import com.bytechef.commons.util.JsonUtils;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.yaml.snakeyaml.DumperOptions;
import org.yaml.snakeyaml.DumperOptions.FlowStyle;
import org.yaml.snakeyaml.DumperOptions.ScalarStyle;
import org.yaml.snakeyaml.LoaderOptions;
import org.yaml.snakeyaml.Yaml;
import org.yaml.snakeyaml.constructor.SafeConstructor;
import org.yaml.snakeyaml.error.YAMLException;
import org.yaml.snakeyaml.nodes.MappingNode;
import org.yaml.snakeyaml.nodes.Node;
import org.yaml.snakeyaml.nodes.NodeTuple;
import org.yaml.snakeyaml.nodes.ScalarNode;
import org.yaml.snakeyaml.nodes.Tag;
import org.yaml.snakeyaml.representer.Representer;
import tools.jackson.core.JacksonException;

/**
 * @version ee
 *
 * @author Ivica Cardic
 */
public class OpenApiSpecificationEditor {

    private static final Set<String> HTTP_METHODS = Set.of("delete", "get", "patch", "post", "put");
    private static final Set<String> PATH_ITEM_OPERATION_KEYS = Set.of(
        "$ref", "delete", "get", "head", "options", "patch", "post", "put", "trace");
    private static final String OPERATION_ID = "operationId";
    private static final String PATHS = "paths";
    private static final String SUMMARY = "summary";

    private final MappingNode rootNode;
    private final Yaml yaml;

    private OpenApiSpecificationEditor(MappingNode rootNode, Yaml yaml) {
        this.rootNode = rootNode;
        this.yaml = yaml;
    }

    public static OpenApiSpecificationEditor parse(String specification) {
        Yaml yaml = createYaml();

        String trimmedSpecification = specification.strip();

        Node node = trimmedSpecification.startsWith("{") ? composeJson(yaml, trimmedSpecification)
            : composeYaml(yaml, specification);

        if (!(node instanceof MappingNode mappingNode)) {
            throw new IllegalArgumentException("The specification is not an OpenAPI document");
        }

        return new OpenApiSpecificationEditor(mappingNode, yaml);
    }

    public List<Endpoint> getEndpoints() {
        List<Endpoint> endpoints = new ArrayList<>();

        MappingNode pathsNode = fetchMappingNode(rootNode, PATHS);

        if (pathsNode == null) {
            return endpoints;
        }

        for (NodeTuple pathTuple : pathsNode.getValue()) {
            if (!(pathTuple.getValueNode() instanceof MappingNode pathItemNode)) {
                continue;
            }

            for (NodeTuple operationTuple : pathItemNode.getValue()) {
                String httpMethod = getKey(operationTuple);

                if (HTTP_METHODS.contains(httpMethod) &&
                    operationTuple.getValueNode() instanceof MappingNode operationNode) {

                    endpoints.add(
                        new Endpoint(
                            httpMethod.toUpperCase(Locale.ROOT), getKey(pathTuple),
                            fetchScalar(operationNode, OPERATION_ID), fetchScalar(operationNode, SUMMARY)));
                }
            }
        }

        return endpoints;
    }

    public String getOperation(String path, String httpMethod) {
        MappingNode pathItemNode = getPathItemNode(path, httpMethod);

        MappingNode operationNode = fetchMappingNode(pathItemNode, toKey(httpMethod));

        if (operationNode == null) {
            throw createEndpointNotFoundException(path, httpMethod);
        }

        return serialize(operationNode);
    }

    public void putEndpoint(String path, String httpMethod, Map<String, Object> operation) {
        if (!path.startsWith("/")) {
            throw new IllegalArgumentException("The path '%s' must start with /".formatted(path));
        }

        String operationKey = toKey(httpMethod);

        MappingNode pathsNode = addMappingNodeIfAbsent(rootNode, PATHS);

        MappingNode pathItemNode = addMappingNodeIfAbsent(pathsNode, path);

        putNode(pathItemNode, operationKey, yaml.represent(operation));
    }

    public void removeEndpoint(String path, String httpMethod) {
        MappingNode pathItemNode = getPathItemNode(path, httpMethod);

        String operationKey = toKey(httpMethod);

        List<NodeTuple> operationTuples = pathItemNode.getValue();

        if (!operationTuples.removeIf(operationTuple -> operationKey.equals(getKey(operationTuple)))) {
            throw createEndpointNotFoundException(path, httpMethod);
        }
    }

    public void removePathWithoutOperations(String path) {
        MappingNode pathsNode = fetchMappingNode(rootNode, PATHS);

        MappingNode pathItemNode = pathsNode == null ? null : fetchMappingNode(pathsNode, path);

        if (pathItemNode == null) {
            return;
        }

        List<NodeTuple> operationTuples = pathItemNode.getValue();

        boolean hasOperations = operationTuples.stream()
            .anyMatch(operationTuple -> PATH_ITEM_OPERATION_KEYS.contains(getKey(operationTuple)));

        if (!hasOperations) {
            List<NodeTuple> pathTuples = pathsNode.getValue();

            pathTuples.removeIf(pathTuple -> path.equals(getKey(pathTuple)));
        }
    }

    public String toSpecification() {
        return serialize(rootNode);
    }

    private static MappingNode addMappingNodeIfAbsent(MappingNode parentNode, String key) {
        MappingNode mappingNode = fetchMappingNode(parentNode, key);

        if (mappingNode != null && !CollectionUtils.isEmpty(mappingNode.getValue())) {
            return mappingNode;
        }

        MappingNode newMappingNode = new MappingNode(Tag.MAP, new ArrayList<>(), FlowStyle.BLOCK);

        putNode(parentNode, key, newMappingNode);

        return newMappingNode;
    }

    private static Node composeJson(Yaml yaml, String specification) {
        Object document;

        try {
            document = JsonUtils.read(specification, Object.class);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException(
                "The specification is not valid JSON: " + exception.getOriginalMessage(), exception);
        }

        return yaml.represent(document);
    }

    private static Node composeYaml(Yaml yaml, String specification) {
        try {
            return yaml.compose(new StringReader(specification));
        } catch (YAMLException exception) {
            throw new IllegalArgumentException(
                "The specification is not valid YAML or JSON: " + exception.getMessage(), exception);
        }
    }

    private static IllegalArgumentException createEndpointNotFoundException(String path, String httpMethod) {
        return new IllegalArgumentException("The specification has no endpoint %s %s".formatted(httpMethod, path));
    }

    private static Yaml createYaml() {
        DumperOptions dumperOptions = new DumperOptions();

        dumperOptions.setDefaultFlowStyle(FlowStyle.BLOCK);
        dumperOptions.setProcessComments(true);
        dumperOptions.setSplitLines(false);

        LoaderOptions loaderOptions = new LoaderOptions();

        loaderOptions.setProcessComments(true);

        return new Yaml(
            new SafeConstructor(loaderOptions), new Representer(dumperOptions), dumperOptions, loaderOptions);
    }

    private static @Nullable MappingNode fetchMappingNode(MappingNode parentNode, String key) {
        return fetchNode(parentNode, key) instanceof MappingNode mappingNode ? mappingNode : null;
    }

    private static @Nullable Node fetchNode(MappingNode parentNode, String key) {
        for (NodeTuple nodeTuple : parentNode.getValue()) {
            if (key.equals(getKey(nodeTuple))) {
                return nodeTuple.getValueNode();
            }
        }

        return null;
    }

    private static @Nullable String fetchScalar(MappingNode parentNode, String key) {
        return fetchNode(parentNode, key) instanceof ScalarNode scalarNode ? scalarNode.getValue() : null;
    }

    private static String getKey(NodeTuple nodeTuple) {
        return nodeTuple.getKeyNode() instanceof ScalarNode scalarNode ? scalarNode.getValue() : "";
    }

    private MappingNode getPathItemNode(String path, String httpMethod) {
        MappingNode pathsNode = fetchMappingNode(rootNode, PATHS);

        MappingNode pathItemNode = pathsNode == null ? null : fetchMappingNode(pathsNode, path);

        if (pathItemNode == null) {
            throw createEndpointNotFoundException(path, httpMethod);
        }

        return pathItemNode;
    }

    private static void putNode(MappingNode parentNode, String key, Node valueNode) {
        List<NodeTuple> nodeTuples = parentNode.getValue();

        for (int index = 0; index < nodeTuples.size(); index++) {
            NodeTuple nodeTuple = nodeTuples.get(index);

            if (key.equals(getKey(nodeTuple))) {
                nodeTuples.set(index, new NodeTuple(nodeTuple.getKeyNode(), valueNode));

                return;
            }
        }

        nodeTuples.add(new NodeTuple(new ScalarNode(Tag.STR, key, null, null, ScalarStyle.PLAIN), valueNode));
    }

    private String serialize(Node node) {
        StringWriter stringWriter = new StringWriter();

        yaml.serialize(node, stringWriter);

        return stringWriter.toString();
    }

    private static String toKey(String httpMethod) {
        String key = httpMethod.toLowerCase(Locale.ROOT);

        if (!HTTP_METHODS.contains(key)) {
            throw new IllegalArgumentException(
                "The HTTP method must be DELETE, GET, PATCH, POST or PUT, got '%s'".formatted(httpMethod));
        }

        return key;
    }

    public record Endpoint(
        String httpMethod, String path, @Nullable String operationId, @Nullable String summary) {
    }
}
