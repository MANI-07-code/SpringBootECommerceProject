# Spring Boot E-Commerce Platform

A RESTful e-commerce backend built with **Java, Spring Boot, Spring Security, JWT, Spring Data JPA, and MySQL**. The application provides APIs for user registration and sign-in, product and category management, shopping carts, delivery addresses, and order placement.

> **Project scope:** This repository contains the backend application and REST APIs. A frontend client is not included.

<p align="left">
  <img src="https://img.shields.io/badge/Java-17-orange?logo=openjdk&logoColor=white" alt="Java 17" />
  <img src="https://img.shields.io/badge/Spring%20Boot-4.1.1-6DB33F?logo=springboot&logoColor=white" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/Spring%20Security-JWT-6DB33F?logo=springsecurity&logoColor=white" alt="Spring Security JWT" />
  <img src="https://img.shields.io/badge/MySQL-8.x-4479A1?logo=mysql&logoColor=white" alt="MySQL" />
  <img src="https://img.shields.io/badge/Maven-Wrapper-C71A36?logo=apachemaven&logoColor=white" alt="Maven" />
  <img src="https://img.shields.io/badge/REST-API-informational" alt="REST API" />
</p>

## Table of Contents

- [Overview](#overview)
- [Features](#features)
- [User Roles](#user-roles)
- [Technology Stack](#technology-stack)
- [Application Architecture](#application-architecture)
- [Data Model](#data-model)
- [Getting Started](#getting-started)
- [API Reference](#api-reference)
- [Authentication Flow](#authentication-flow)
- [Example Requests](#example-requests)
- [Configuration](#configuration)
- [Project Structure](#project-structure)
- [Testing and Monitoring](#testing-and-monitoring)
- [Security and Production Readiness](#security-and-production-readiness)
- [Future Enhancements](#future-enhancements)

## Overview

This project implements the backend services for an online shopping platform. It organizes the main e-commerce operations into REST APIs and a layered Spring Boot application.

Users can create accounts, sign in, browse products and categories, manage a shopping cart, save delivery addresses, and place orders. Product and category APIs support pagination and sorting, while product search supports keyword-based lookup. The application uses JPA entities and repositories to persist data in MySQL and DTOs to shape API requests and responses.

The codebase also includes role concepts for **ROLE_USER**, **ROLE_SELLER**, and **ROLE_ADMIN**, JWT-based authentication using a cookie, validation, centralized exception handling, and Spring Boot Actuator endpoints.

## Features

### Authentication and user management

- User registration and sign-in endpoints.
- Password hashing using BCrypt.
- JWT creation and validation.
- JWT transport through an authentication cookie.
- Sign-out endpoint that clears the authentication cookie.
- User details and current username endpoints.
- Role model with user, seller, and administrator roles.

### Product and category management

- Create, update, retrieve, and delete product records.
- Organize products by category.
- Retrieve products by category.
- Search products by keyword.
- Paginated and sorted product and category listings.
- Product image upload using multipart form data.
- Product pricing fields for price, discount, and calculated special price.
- Update cart pricing when a product is updated.

### Shopping cart

- Add products to a cart with a requested quantity.
- Retrieve cart information.
- Retrieve the current user's cart.
- Increase or decrease the quantity of a cart item.
- Remove products from a cart.
- Maintain cart totals through cart service operations.

### Addresses and orders

- Create and manage delivery addresses.
- Retrieve addresses associated with a user.
- Place an order using the current user's cart and a selected address.
- Store order items, prices, quantities, payment details, and order metadata.
- Decrease product stock when an order is placed.
- Clear cart items after successful order processing.

> **Payment integration note:** The current order service accepts payment-provider fields such as payment ID, provider name, status, and response message from the request. The repository does not show a live payment gateway SDK or server-to-server payment verification flow. Treat this as payment metadata handling, not as a production-ready payment integration.

## User Roles

The application defines three roles:

| Role | Intended responsibility |
|---|---|
| ROLE_USER | Browse products, manage a cart, maintain addresses, and place orders |
| ROLE_SELLER | Manage seller-associated products |
| ROLE_ADMIN | Manage product and category catalog data |

The signup request accepts an optional roles field. When roles are not supplied, the backend assigns ROLE_USER by default.

**Important:** The current Spring Security configuration uses permit-all authorization for every request. The role model and endpoint naming are present, but role-based endpoint protection is not currently enforced by that configuration. See [Security and Production Readiness](#security-and-production-readiness) before deploying.

## Technology Stack

| Technology | Purpose |
|---|---|
| Java 17 | Application language and compilation target |
| Spring Boot 4.1.1 | Application framework |
| Spring WebMVC | REST API development |
| Spring Data JPA | Repository abstraction and persistence |
| Hibernate | ORM implementation |
| Spring Security | Authentication infrastructure |
| JSON Web Token (JJWT 0.13.0) | JWT creation and validation |
| BCrypt | Password hashing |
| MySQL | Relational database |
| ModelMapper | Entity and DTO mapping |
| Jakarta Validation | Request and model validation |
| Maven Wrapper | Project build and dependency management |
| Spring Boot Actuator | Application health and metrics endpoints |

## Application Architecture

The application follows a layered architecture that separates HTTP handling, business logic, persistence, and security.

~~~mermaid
flowchart TD
    Client[API Client / Postman]
    Controllers[REST Controllers]
    Services[Service Layer]
    Repositories[Spring Data JPA Repositories]
    Models[JPA Entity Models]
    Database[(MySQL Database)]

    Client --> Controllers
    Controllers --> Services
    Services --> Repositories
    Repositories --> Models
    Models --> Database

    Security[Spring Security + JWT Cookie Filter]
    Client -. Authentication Cookie .-> Security
    Security -. Security Context .-> Controllers
~~~

### Layer responsibilities

- **Controller:** Defines REST endpoints, accepts request data, and returns HTTP responses.
- **Service:** Implements product, category, cart, address, and order business operations.
- **Repository:** Provides database access through Spring Data JPA.
- **Model:** Defines persistent entities and their relationships.
- **Payload / DTO:** Carries API request and response data without exposing entities directly.
- **Security:** Handles authentication using Spring Security, a JWT filter, and JWT utility methods.
- **Exceptions:** Defines application exceptions and centralized exception responses.

## Data Model

The main domain entities in the current repository are:

| Entity | Responsibility |
|---|---|
| User | Stores account details and assigned roles |
| Role | Stores ROLE_USER, ROLE_SELLER, and ROLE_ADMIN |
| Category | Groups related products |
| Product | Stores product information, stock, price, discount, image, category, and seller |
| Cart | Represents a user's shopping cart and its total |
| CartItem | Represents a product and quantity inside a cart |
| Address | Stores a user's delivery address |
| Order | Stores order date, amount, status, address, and payment reference |
| OrderItem | Stores the products and quantities included in an order |
| Payment | Stores payment method and payment-provider response metadata |

### Main entity relationships

- **User–Role:** Many-to-many. A user can have one or more roles, and a role can be assigned to multiple users.
- **User–Address:** One-to-many. A user can save multiple delivery addresses.
- **User–Cart:** One-to-one. A user is associated with a cart.
- **Category–Product:** One-to-many. A category can contain multiple products; each product belongs to a category.
- **User–Product:** One-to-many from the seller side. A seller can be associated with multiple products.
- **Cart–CartItem:** One-to-many. A cart contains multiple cart items.
- **Product–CartItem:** One-to-many. A product can appear in multiple carts.
- **Order–OrderItem:** One-to-many. An order contains one or more order items.
- **Order–Payment:** One-to-one. An order is associated with a payment record.
- **Order–Address:** Many-to-one. An address can be referenced by multiple orders.

~~~mermaid
erDiagram
    USER }o--o{ ROLE : has
    USER ||--o{ ADDRESS : saves
    USER ||--o| CART : owns
    USER ||--o{ PRODUCT : sells
    CATEGORY ||--o{ PRODUCT : contains
    CART ||--o{ CART_ITEM : contains
    PRODUCT ||--o{ CART_ITEM : appears_in
    ORDER ||--|{ ORDER_ITEM : contains
    PRODUCT ||--o{ ORDER_ITEM : ordered_as
    ORDER ||--|| PAYMENT : has
    ADDRESS ||--o{ ORDER : used_for
~~~

## Getting Started

### Prerequisites

- Java Development Kit (JDK) 17
- MySQL 8.x
- Git
- An API client such as Postman or curl

The repository includes the Maven Wrapper, so a separate Maven installation is not required.

### 1. Clone the repository

~~~bash
git clone https://github.com/MANI-07-code/SpringBootECommerceProject.git
cd SpringBootECommerceProject
~~~

### 2. Create the MySQL database

Start your MySQL server and create the database:

~~~sql
CREATE DATABASE ecommerce;
~~~

The current application configuration connects to:

| Setting | Current value |
|---|---|
| Database | ecommerce |
| Host | localhost |
| Port | 3306 |
| Username | root |
| Password | Configured in application.properties |

Update the datasource settings in src/main/resources/application.properties to match your local MySQL setup.

### 3. Configure the application

Review the following properties in src/main/resources/application.properties:

~~~properties
spring.datasource.url=jdbc:mysql://localhost:3306/ecommerce
spring.datasource.username=root
spring.datasource.password=YOUR_DB_PASSWORD

spring.jpa.hibernate.ddl-auto=update
spring.jpa.show-sql=true

project.image=images/

spring.app.jwtSecret=YOUR_BASE64_ENCODED_JWT_SECRET
spring.app.jwtExpirationMs=3000000
spring.ecom.app.jwtCookieName=springBootEcom
~~~

The JWT utility decodes the configured signing secret as Base64. Use a sufficiently strong, randomly generated secret and keep it outside source control. The value shown above is a placeholder, not a usable signing key.

### 4. Run the application

On Linux or macOS:

~~~bash
chmod +x mvnw
./mvnw spring-boot:run
~~~

On Windows:

~~~bat
mvnw.cmd spring-boot:run
~~~

The application uses the default Spring Boot port **8080**, unless you configure a different port.

### 5. Verify the application

The Actuator endpoints exposed by the current configuration include:

- http://localhost:8080/actuator/health
- http://localhost:8080/actuator/metrics

Use Postman or curl to test the REST endpoints described below.

## API Reference

All endpoints below are declared by the current controllers. Route names such as /public and /admin are URL conventions in this codebase; they should not be considered proof of authorization because the current security configuration permits all requests.

### Authentication — /api/auth

| Method | Endpoint | Description |
|---|---|---|
| POST | /api/auth/signup | Register a user |
| POST | /api/auth/signin | Authenticate a user and set the JWT cookie |
| GET | /api/auth/username | Return the authenticated username |
| GET | /api/auth/user | Return the authenticated user's details and roles |
| POST | /api/auth/signout | Clear the JWT cookie |

### Products — /api

| Method | Endpoint | Description |
|---|---|---|
| POST | /api/admin/categories/{categoryId}/product | Add a product to a category |
| GET | /api/public/products | Retrieve products with pagination and sorting |
| GET | /api/public/categories/{categoryId}/products | Retrieve products in a category |
| GET | /api/public/products/keyword/{keyword} | Search products by keyword |
| PUT | /api/admin/products/{productId} | Update a product |
| DELETE | /api/admin/products/{productId} | Delete a product |
| PUT | /api/products/{productId}/image | Upload or update a product image |

Product and category listing endpoints accept these query parameters:

| Parameter | Description |
|---|---|
| pageNumber | Zero-based page index; default is 0 |
| pageSize | Number of records per page; default is 50 |
| sortBy | Entity field used for sorting |
| sortOrder | Use asc for ascending; other values select descending |

### Categories — /api

| Method | Endpoint | Description |
|---|---|---|
| GET | /api/public/categories | Retrieve paginated categories |
| POST | /api/public/categories | Create a category |
| PUT | /api/public/categories/{categoryId} | Update a category |
| DELETE | /api/admin/categories/{categoryId} | Delete a category |

### Shopping cart — /api

| Method | Endpoint | Description |
|---|---|---|
| POST | /api/carts/products/{productId}/quantity/{quantity} | Add a product and quantity to the cart |
| GET | /api/carts | Retrieve cart records |
| GET | /api/carts/users/cart | Retrieve the current user's cart |
| PUT | /api/cart/products/{productId}/quantity/{operation} | Update cart quantity; use the operation value to increase or decrease |
| DELETE | /api/carts/{cartId}/product/{productId} | Remove a product from a cart |

For the quantity update endpoint, the current implementation decreases the quantity only when operation is delete; other values increase it.

### Addresses — /api

| Method | Endpoint | Description |
|---|---|---|
| POST | /api/addresses | Create an address for the current user |
| GET | /api/addresses | Retrieve address records |
| GET | /api/address/{addressId} | Retrieve an address by ID |
| GET | /api/user/addresses | Retrieve the current user's addresses |
| PUT | /api/address/{addressId} | Update an address |
| DELETE | /api/address/{addressId} | Delete an address |

### Orders — /api

| Method | Endpoint | Description |
|---|---|---|
| POST | /api/order/users/payments/{paymentMethod} | Place an order using the current user's cart and an address |

The order request includes an address ID and payment metadata fields. See the example below.

## Authentication Flow

The current implementation uses JWT stored in an HTTP cookie rather than returning the token in the JSON response.

1. A user registers using the signup endpoint.
2. The user signs in with a username and password.
3. Spring Security authenticates the credentials.
4. The application generates a JWT and returns it in the Set-Cookie response header.
5. The client sends the cookie with subsequent API requests.
6. The JWT filter reads the cookie, validates the token, loads the user, and sets the Spring Security authentication context.
7. The sign-out endpoint returns a cookie intended to clear the token.

The configured JWT expiration is **3,000,000 milliseconds (50 minutes)**. The current cookie generation code sets a 24-hour max age and configures HttpOnly as false; these settings should be reviewed and corrected before production use.

## Example Requests

Replace sample values and IDs with records from your local database. The examples use curl and a cookie jar to retain the JWT returned during sign-in.

### 1. Register a user

~~~bash
curl -X POST http://localhost:8080/api/auth/signup \
  -H "Content-Type: application/json" \
  -d '{
    "username": "alex",
    "email": "alex@example.com",
    "password": "ChangeMe123"
  }'
~~~

When the roles field is omitted, the application assigns the default user role.

### 2. Sign in and save the authentication cookie

~~~bash
curl -i -c cookies.txt -X POST http://localhost:8080/api/auth/signin \
  -H "Content-Type: application/json" \
  -d '{
    "username": "alex",
    "password": "ChangeMe123"
  }'
~~~

The response includes user information and a Set-Cookie header. The cookie jar saves the authentication cookie.

### 3. Browse products

~~~bash
curl "http://localhost:8080/api/public/products?pageNumber=0&pageSize=10&sortBy=price&sortOrder=asc"
~~~

### 4. Browse categories

~~~bash
curl "http://localhost:8080/api/public/categories?pageNumber=0&pageSize=10"
~~~

### 5. Add a product to the cart

~~~bash
curl -b cookies.txt -X POST \
  http://localhost:8080/api/carts/products/1/quantity/2
~~~

This example adds two units of product ID 1 to the current user's cart.

### 6. Retrieve the current user's cart

~~~bash
curl -b cookies.txt \
  http://localhost:8080/api/carts/users/cart
~~~

### 7. Add a delivery address

~~~bash
curl -b cookies.txt -X POST http://localhost:8080/api/addresses \
  -H "Content-Type: application/json" \
  -d '{
    "street": "12 Lake View Road",
    "building": "Green Residency",
    "city": "Chennai",
    "state": "Tamil Nadu",
    "country": "India",
    "pincode": "600001"
  }'
~~~

### 8. Place an order

~~~bash
curl -b cookies.txt -X POST \
  http://localhost:8080/api/order/users/payments/CARD \
  -H "Content-Type: application/json" \
  -d '{
    "addressId": 1,
    "paymentMethod": "CARD",
    "pgPaymentId": "demo-payment-001",
    "pgStatus": "SUCCESS",
    "pgResponseMessage": "Demo payment metadata",
    "pgName": "DemoProvider"
  }'
~~~

The current service copies the cart items into order items, stores the supplied payment metadata, reduces product stock, and removes the cart items. Use a real payment provider integration and verify payment status on the server before accepting real transactions.

## Configuration

The primary configuration file is:

~~~text
src/main/resources/application.properties
~~~

Important application properties:

| Property | Purpose |
|---|---|
| spring.datasource.url | MySQL JDBC connection URL |
| spring.datasource.username | Database username |
| spring.datasource.password | Database password |
| spring.jpa.hibernate.ddl-auto | Hibernate schema management mode |
| spring.jpa.show-sql | Enables SQL statement logging |
| project.image | Directory used for uploaded product images |
| spring.app.jwtSecret | Base64-encoded JWT signing secret |
| spring.app.jwtExpirationMs | JWT expiration in milliseconds |
| spring.ecom.app.jwtCookieName | Authentication cookie name |
| management.endpoints.web.exposure.include | Exposed Actuator endpoints |

## Project Structure

~~~text
src/
├── main/
│   ├── java/com/springBoot/ecommerce/
│   │   ├── config/             # Application constants and bean configuration
│   │   ├── controller/         # REST controllers
│   │   ├── enumPack/           # Application role enum
│   │   ├── model/              # JPA entities
│   │   ├── payload/            # Request and response DTOs
│   │   ├── Repository/         # Spring Data JPA repositories
│   │   ├── security/           # JWT, filters, and security configuration
│   │   ├── service/            # Business services and implementations
│   │   ├── util/               # Authentication utilities
│   │   └── Exceptions/         # Custom exceptions and global handler
│   └── resources/
│       └── application.properties
└── test/
    └── java/com/springBoot/ecommerce/
        └── ECommerceApplicationTests.java

pom.xml
mvnw
mvnw.cmd
~~~

## Testing and Monitoring

Run the test suite using the Maven Wrapper.

Linux or macOS:

~~~bash
./mvnw test
~~~

Windows:

~~~bat
mvnw.cmd test
~~~

The repository currently contains an application-context test. Additional service, repository, controller, security, and end-to-end tests would improve confidence in the main shopping and order workflows.

Spring Boot Actuator is included, with health and metrics endpoints configured for exposure:

- GET /actuator/health
- GET /actuator/metrics

## Security and Production Readiness

The codebase includes useful security components, but the current configuration requires further work before production deployment.

**Important findings from the current source:**

1. **Authorization is not enforced:** The security filter chain currently configures any request as permit-all. Configure explicit role-based access rules for seller, admin, and user operations.
2. **Role selection during signup:** The signup DTO accepts a roles field, and the registration controller maps supplied role names to database roles. Do not allow public users to self-assign privileged roles. Assign roles through a trusted administrative workflow.
3. **Credentials are committed:** The checked-in properties file contains a database password and JWT secret. Rotate these values and load secrets from environment variables or a secrets manager.
4. **Cookie flags need hardening:** The JWT cookie is currently created with HttpOnly disabled. Enable HttpOnly and Secure in HTTPS deployments, configure an appropriate SameSite policy, and align cookie lifetime with JWT expiration.
5. **Payment verification is not shown:** Never rely only on payment metadata supplied by the client. Verify provider transactions server-to-server and validate payment status before creating or finalizing an order.
6. **Database schema strategy:** The current configuration uses Hibernate ddl-auto=update. Consider Flyway or Liquibase migrations for controlled schema changes.
7. **File upload validation:** Add file size limits, content-type and file-signature validation, safe storage, and filename handling for product images.
8. **Logging:** Review verbose Spring and Hibernate debug logging before deploying to production. Avoid logging credentials, tokens, or sensitive customer information.

The current configuration is suitable for local learning and development only after you have supplied your own local database settings. Do not expose it publicly with the checked-in secrets and authorization settings.

## Future Enhancements

Potential improvements for the next version:

- Enforce role-based authorization for all protected routes.
- Move secrets and database settings to environment-based configuration.
- Integrate a real payment gateway with server-side verification and webhook handling.
- Add order status transitions, cancellation, and refund workflows.
- Add stock validation and concurrency-safe inventory updates.
- Add product reviews, ratings, and wishlists.
- Add pagination and filtering to cart, order, and address APIs where appropriate.
- Add comprehensive automated tests and API documentation.
- Add a React frontend for customer, seller, and admin experiences.
- Add Docker Compose and CI/CD workflows for repeatable deployment.

---

## Author

**Manikandan**

- GitHub: [MANI-07-code](https://github.com/MANI-07-code)
- Project: [Spring Boot E-Commerce Project](https://github.com/MANI-07-code/SpringBootECommerceProject)

Feedback and suggestions are welcome.
