#!/usr/bin/env bash

curl --location 'http://localhost:8000/log' \
--header 'Content-Type: application/x-ndjson' \
--header 'Authorization: Basic bG9nZ2VyOjFTdjRDNXRHcChbTw==' \
--data '{
   "session": "ff0000",
   "id": "b8958b80-2377-4455-b045-b01597ca4180",
   "idParent": "541caa15-39ad-4b70-bf55-16657c73875d",
   "direction": "out",
   "modifyDate": "2026-12-01 19:01:49",
   "error": false,
   "requestPayload": "{\"orderId\":\"ORD-1042\",\"items\":[{\"sku\":\"SKU-4831\",\"quantity\":2}]}",
   "url": "https://inventory.example.com/v1/reservations",
   "method": "POST",
   "responseStatus": 201,
   "responsePayload": "{\"reservationId\":\"RES-7612\",\"warehouse\":\"MXP-01\",\"state\":\"reserved\"}",
   "domain": "inventory",
   "user": "demo-buyer",
   "idx": [
      "res-7612",
      "sku-4831"
   ],
   "line": {
      "file": "ReservationController.java",
      "class": "com.example.inventory.ReservationController",
      "method": "reserveInventory",
      "line": 12
   },
   "info": "Stock reserved for order ORD-1042",
   "api": "reserveInventory",
   "fromCache": false,
   "timeMills": '"$((30 + RANDOM % 150))"'
}'
curl --location 'http://localhost:8000/log' \
--header 'Content-Type: application/x-ndjson' \
--header 'Authorization: Basic bG9nZ2VyOjFTdjRDNXRHcChbTw==' \
--data '{
   "id": "541caa15-39ad-4b70-bf55-16657c73875d",
   "word": "ord-1042"
}'

curl --location 'http://localhost:8000/log' \
--header 'Content-Type: application/x-ndjson' \
--header 'Authorization: Basic bG9nZ2VyOjFTdjRDNXRHcChbTw==' \
--data '{
   "session": "ff0000",
   "id": "541caa15-39ad-4b70-bf55-16657c73875d",
   "idParent": null,
   "direction": "in",
   "modifyDate": "2026-12-01 19:01:48",
   "error": false,
   "requestPayload": "{\"customerId\":\"CUS-218\",\"items\":[{\"sku\":\"SKU-4831\",\"quantity\":2}],\"currency\":\"EUR\"}",
   "url": "https://sales.example.com/v1/orders",
   "method": "POST",
   "responseStatus": 201,
   "responsePayload": "{\"orderId\":\"ORD-1042\",\"state\":\"confirmed\",\"total\":79.8,\"currency\":\"EUR\"}",
   "domain": "sales",
   "api": "createOrder",
   "idx": [
      "cus-218",
      "demo-buyer"
   ],
   "user": "demo-buyer",
   "line": {
      "file": "OrderController.java",
      "class": "com.example.sales.OrderController",
      "method": "createOrder",
      "line": 12
   },
   "fromCache": false,
   "timeMills": '"$((200 + RANDOM % 500))"'
}'

curl --location 'http://localhost:8000/log' \
--header 'Content-Type: application/x-ndjson' \
--header 'Authorization: Basic bG9nZ2VyOjFTdjRDNXRHcChbTw==' \
--data '{
   "session": "aabbcc",
   "id": "2a89b2fa-8f6e-45d1-af1d-55ce6b7172fa",
   "idParent": null,
   "direction": "in",
   "modifyDate": "2026-12-01 19:01:47",
   "error": false,
   "requestPayload": "{\"supplierId\":\"SUP-082\",\"items\":[{\"sku\":\"SKU-7319\",\"quantity\":50,\"unitCost\":12.5}],\"currency\":\"EUR\"}",
   "url": "https://procurement.example.com/v1/purchase-orders",
   "method": "POST",
   "responseStatus": 202,
   "responsePayload": "{\"purchaseOrderId\":\"PO-7601\",\"state\":\"pending_approval\",\"total\":625,\"currency\":\"EUR\"}",
   "domain": "procurement",
   "api": "submitPurchaseOrder",
   "idx": [
      "po-7601",
      "sup-082",
      "demo-procurement"
   ],
   "user": "demo-procurement",
   "line": {
      "file": "PurchaseOrderController.java",
      "class": "com.example.procurement.PurchaseOrderController",
      "method": "submitPurchaseOrder",
      "line": 12
   },
   "fromCache": false,
   "timeMills": '"$((80 + RANDOM % 320))"'
}'
curl --location 'http://localhost:8000/log' \
--header 'Content-Type: application/x-ndjson' \
--header 'Authorization: Basic bG9nZ2VyOjFTdjRDNXRHcChbTw==' \
--data '{
   "session": "ffbbcc",
   "id": "3b1c07da-fa1d-48b5-91a9-c9549577ee0a",
   "idParent": "0d3f24f2-66e4-4cc1-9965-06b248f45100",
   "direction": "info",
   "modifyDate": "2026-12-01 19:01:46",
   "error": false,
   "requestPayload":null,
   "url": "https://audit.example.com/v1/dispatch-events",
   "method": "POST",
   "responseStatus": 202,
   "responsePayload":null,
   "domain": "audit",
   "user": "demo-fulfillment",
   "idx": [
      "evt-6275"
   ],
   "line": {
      "file": "DispatchAuditController.java",
      "class": "com.example.audit.DispatchAuditController",
      "method": "recordDispatchAttempt",
      "line": 12
   },
   "info": "Carrier label requested for shipment SHP-8830",
   "api": "recordDispatchAttempt"
}'
curl --location 'http://localhost:8000/log' \
--header 'Content-Type: application/x-ndjson' \
--header 'Authorization: Basic bG9nZ2VyOjFTdjRDNXRHcChbTw==' \
--data '{
   "session": "ffbbcc",
   "id": "4c423cf7-dc3c-499e-9a6e-afa730e00241",
   "idParent": "0d3f24f2-66e4-4cc1-9965-06b248f45100",
   "direction": "inout",
   "modifyDate": "2026-12-01 19:01:46",
   "error": false,
   "requestPayload": "{\"postalCode\":\"20121\",\"city\":\"Milano\",\"countryCode\":\"IT\"}",
   "url": "https://address.example.com/v1/addresses/validate",
   "method": "POST",
   "responseStatus": 200,
   "responsePayload": "{\"valid\":true,\"normalized\":{\"postalCode\":\"20121\",\"city\":\"Milano\",\"countryCode\":\"IT\"}}",
   "domain": "address-validation",
   "user": "demo-fulfillment",
   "idx": [
      "address-check"
   ],
   "line": {
      "file": "AddressController.java",
      "class": "com.example.address.AddressController",
      "method": "validateDeliveryAddress",
      "line": 12
   },
   "info": "Delivery address validated",
   "api": "validateDeliveryAddress",
   "fromCache": true,
   "timeMills": 0
}'
curl --location 'http://localhost:8000/log' \
--header 'Content-Type: application/x-ndjson' \
--header 'Authorization: Basic bG9nZ2VyOjFTdjRDNXRHcChbTw==' \
--data '{
   "session": "ffbbcc",
   "id": "3df90460-9794-415b-9e14-6c899a644bb1",
   "idParent": "0d3f24f2-66e4-4cc1-9965-06b248f45100",
   "direction": "out",
   "modifyDate": "2026-12-01 19:01:45",
   "error": false,
   "requestPayload": "{\"shipmentId\":\"SHP-8830\",\"items\":[{\"sku\":\"SKU-2574\",\"quantity\":1}]}",
   "url": "https://packing.example.com/v1/packing-plans",
   "method": "POST",
   "responseStatus": 201,
   "responsePayload": "{\"planId\":\"PKG-3370\",\"carton\":\"SMALL\",\"weightKg\":0.8}",
   "domain": "packing",
   "user": "demo-fulfillment",
   "idx": [
      "pkg-3370",
      "sku-2574"
   ],
   "line": {
      "file": "PackingController.java",
      "class": "com.example.packing.PackingController",
      "method": "createPackingPlan",
      "line": 12
   },
   "info": "Packing plan selected",
   "api": "createPackingPlan",
   "fromCache": false,
   "timeMills": '"$((20 + RANDOM % 90))"'
}'

curl --location 'http://localhost:8000/log' \
--header 'Content-Type: application/x-ndjson' \
--header 'Authorization: Basic bG9nZ2VyOjFTdjRDNXRHcChbTw==' \
--data '{
   "session": "ffbbcc",
   "id": "0d3f24f2-66e4-4cc1-9965-06b248f45100",
   "idParent": null,
   "direction": "in",
   "modifyDate": "2026-12-01 19:01:46",
   "error": true,
   "requestPayload": "{\"orderId\":\"ORD-1043\",\"carrier\":\"express\",\"packingPlanId\":\"PKG-3370\"}",
   "url": "https://shipping.example.com/v1/shipments/SHP-8830/labels",
   "method": "POST",
   "responseStatus": 503,
   "responsePayload": "{\"error\":{\"code\":\"CARRIER_UNAVAILABLE\",\"message\":\"The carrier label service is temporarily unavailable\",\"retryable\":true}}",
   "domain": "shipping",
   "api": "createShippingLabel",
   "idx": [
      "shp-8830",
      "ord-1043",
      "demo-fulfillment"
   ],
   "user": "demo-fulfillment",
   "line": {
      "file": "ShippingController.java",
      "class": "com.example.shipping.ShippingController",
      "method": "createShippingLabel",
      "line": 12
   },
   "fromCache": false,
   "timeMills": '"$((5000 + RANDOM % 500))"',
   "info": "Carrier rejected the label request for shipment SHP-8830"
}'
