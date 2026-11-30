package org.rybachok.config;

import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.BeanDescription;
import com.fasterxml.jackson.databind.DeserializationConfig;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.cfg.CoercionAction;
import com.fasterxml.jackson.databind.cfg.CoercionInputShape;
import com.fasterxml.jackson.databind.deser.BeanDeserializerBuilder;
import com.fasterxml.jackson.databind.deser.BeanDeserializerModifier;
import com.fasterxml.jackson.databind.deser.NullValueProvider;
import com.fasterxml.jackson.databind.deser.std.StdDeserializer;
import com.fasterxml.jackson.databind.exc.InvalidNullException;
import com.fasterxml.jackson.databind.module.SimpleModule;
import com.fasterxml.jackson.databind.type.LogicalType;
import com.fasterxml.jackson.databind.util.AccessPattern;
import org.rybachok.dto.UserInput;
import org.springframework.boot.autoconfigure.jackson.Jackson2ObjectMapperBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.io.IOException;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;

@Configuration(proxyBeanMethods = false)
class ApiWebConfiguration {
    @Bean
    Jackson2ObjectMapperBuilderCustomizer strictScalars() {
        return builder -> builder.postConfigurer(mapper -> {
            mapper.coercionConfigFor(LogicalType.Integer)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.String, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.EmptyString, CoercionAction.Fail);
            mapper.coercionConfigFor(LogicalType.Boolean)
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.String, CoercionAction.Fail);
            mapper.coercionConfigFor(LogicalType.Textual)
                    .setCoercion(CoercionInputShape.Integer, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Float, CoercionAction.Fail)
                    .setCoercion(CoercionInputShape.Boolean, CoercionAction.Fail);
        });
    }

    @Bean
    SimpleModule apiJsonModule() {
        var module = new SimpleModule("api-json");
        module.setDeserializerModifier(new BeanDeserializerModifier() {
            @Override
            public BeanDeserializerBuilder updateBuilder(
                    DeserializationConfig config, BeanDescription bean, BeanDeserializerBuilder builder
            ) {
                var type = bean.getBeanClass();
                if (isRequestRecord(type)) {
                    var arguments = builder.getValueInstantiator().getFromObjectArguments(config);
                    for (int i = 0; i < arguments.length; i++) {
                        var property = arguments[i];
                        arguments[i] = property.withNullProvider(new NullValueProvider() {
                            @Override
                            public Object getNullValue(DeserializationContext context) throws InvalidNullException {
                                throw InvalidNullException.from(context, property.getFullName(), property.getType());
                            }

                            @Override
                            public Object getAbsentValue(DeserializationContext context) {
                                return null;
                            }

                            @Override
                            public AccessPattern getNullAccessPattern() {
                                return AccessPattern.DYNAMIC;
                            }
                        });
                        builder.addOrReplaceProperty(arguments[i], true);
                    }
                }
                return builder;
            }
        });
        module.addDeserializer(LocalDate.class, new StdDeserializer<LocalDate>(LocalDate.class) {
            @Override
            public LocalDate deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                if (parser.hasToken(JsonToken.VALUE_STRING) && parser.getText().matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) {
                    try {
                        return LocalDate.parse(parser.getText());
                    } catch (DateTimeParseException ignored) {
                        // Некорректная календарная дата получает тот же ответ, что и неверный формат.
                    }
                }
                return context.reportInputMismatch(LocalDate.class, "Укажите дату в формате YYYY-MM-DD");
            }
        });
        return module;
    }

    private static boolean isRequestRecord(Class<?> type) {
        var enclosing = type.getEnclosingClass();
        return type.isRecord() && type.getPackageName().equals(UserInput.class.getPackageName())
                && (type.getSimpleName().endsWith("Input")
                || (enclosing != null && enclosing.getSimpleName().endsWith("Input")));
    }
}
