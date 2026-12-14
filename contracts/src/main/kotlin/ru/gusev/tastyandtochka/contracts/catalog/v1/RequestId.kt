package ru.gusev.tastyandtochka.contracts.catalog.v1

import io.grpc.Metadata

val grpcRequestIdKey: Metadata.Key<String> = Metadata.Key.of("x-request-id", Metadata.ASCII_STRING_MARSHALLER)
