# Technical decisions

## Why a monolith

Microservices are very popular today. When the business domain is truly complex, "divide and conquer" is ideal: the
system can be split into independent parts. In my experience, though, it is not always the right choice.

Microservices have drawbacks. They are harder to support and debug: a bug has to be traced across several services and
the network between them. Every service costs money because it needs its own infrastructure. If the system is split
the wrong way, the result is a complicated environment that needs strong infrastructure expertise, and every running
service is expensive.

So I start by understanding the domain. If the domain does not call for frequent, large changes, I start with a
monolith. A stateless monolith in the cloud with auto scaling has good prospects: when the load grows, the cloud
simply starts more instances of the application.

Even before choosing an architecture, it is important to make a basic load estimate: how many requests per second
(RPS) to expect, how much data, and how much load the database will take. If these numbers are at least roughly known
and they justify it, you can start with microservices right away. If nothing is really known, a monolith is a good
start.

The functionality in the task requirements fits a monolith completely. The application is stateless, so it can scale
automatically, and this architecture will last a long time.

There is also an argument from the project itself. When a metric arrives, the device, its rules and its alerts are
locked in one transaction. This is what guarantees that a rule has at most one open alert. If these parts lived in
different services, we would need distributed transactions or sagas. That is far more complex and makes no sense for
such a small domain.

## Which monolith

A modular monolith would also work, but it has more overhead on boundaries: modules and their public interfaces have
to be defined up front, and then you have to keep modules from depending on each other directly. For a small domain
that is extra work.

I chose a layered monolith (controller → service → repository). Almost every developer knows this approach, so the
code is easy to maintain, and that matters a lot.

The layered architecture has a downside too. As functionality grows, classes of different features sit in the same
packages (`service`, `controller`), and the boundaries between features blur. In this project ArchUnit rules partly
hold this back by checking the dependencies between layers.

## What was added beyond the requirements

### Operator authentication

The task says nothing about API access, but leaving device and rule management open to the whole internet would be a
bit too generous. So I added simple operator authentication with JWT: an operator registers, logs in with email and
password and receives a token. With this token they work only with their own devices, rules and alerts.

### Device authentication

For devices, I looked into how IoT devices are usually authenticated and which protocols are used for it. There are
several options: a certificate per device (mutual TLS), exchanging a key for a short-lived token, signing every request
(HMAC), or a permanent key in a header. The devices in this task send plain REST requests, so I chose the simplest
reliable option: a personal device key in the `X-Device-Key` header.

The key is created when a device is registered through the API: the service generates 256 random bits, adds the `dmk_`
prefix and shows the key once in the response. The database stores only its SHA-256 hash, so even if the database
leaks, the device keys stay secret.

Of course, in a real project these details should be known up front: which devices must be supported and which
protocol they use to talk to the server. The choice of authentication depends on that.

### Notifications

Operators cannot watch the alert list all day; they have other things to do. So I added email notifications: an
operator learns about serious alerts even when they are not in the system. Notification channels follow the strategy
pattern, so if SMS or push is needed, adding one more implementation is enough.

### CI and Docker

- **CI** (GitHub Actions) checks the code style, builds the jar, runs the tests and builds the Docker image from that
  same jar.
- **The Dockerfile** does not compile anything; it only packages the ready jar. The image is small (Alpine with JRE
  25), the application does not run as root, and the container has a health check.
- **Docker Compose** starts the application together with PostgreSQL in one command. The application starts only once
  the database is ready.

### API documentation and monitoring

I added Swagger UI so the API can be explored and tried right in the browser, and Spring Boot Actuator to check the
application's health. Thanks to Actuator, connecting monitoring and logs later will be easy: Grafana, ELK or
CloudWatch.

## Dependencies

Vulnerabilities are found in popular libraries very often these days, and every new dependency also brings its own
transitive ones. So I try not to add libraries without a real need and, where possible, use what Spring Boot already
provides.

For JWT I took the OAuth2 Resource Server starter, although I could have used only basic Spring Security and written my
own filter with a library such as jjwt. Resource Server is part of Spring Security as well, but it already has a ready
filter: it extracts the token from the header, checks the signature and expiry, and answers 401 the standard way. Less
custom security code means fewer places for mistakes. Another plus: if operators later log in through an external
service (Keycloak, Auth0 or AWS Cognito), the switch will be simple: replace our token decoder with that service's key
URL in the settings and remove our own register and login endpoints.

For DTO mapping I did not add MapStruct, even though it is very popular. For a small number of DTOs it is simpler to
write the mapping by hand: such code is easy to read and debug, and there are no generated classes.

## Services without interfaces

It used to be very common to give every service an "interface + implementation" pair (`DeviceService` and
`DeviceServiceImpl`). Back then there were reasons for it: Spring built transaction proxies through interfaces, and
mocks in tests were easier to create for interfaces.

Those reasons are gone now. By default Spring creates proxies for classes directly (CGLIB), and Mockito can mock plain
classes. An interface with a single implementation only doubles the number of files, and reading the code means
jumping from the interface to the implementation every time.

So the services in this project are plain classes. An interface appears only where there really are several
implementations: `NotificationSender` describes a notification channel, and each channel (email now, SMS or push
later) has its own implementation.

## Instructions for the AI agent

I did not put all the agent's rules into one big `CLAUDE.md`. The model's context is limited, and `CLAUDE.md` is
loaded in full in every session. The bigger it is, the more tokens go to rules the current task does not need.

So `CLAUDE.md` keeps only the essentials: domain, architecture, key decisions and commands. The detailed rules are
split into separate files in `.claude/rules/`: Java and Spring, migrations, tests. Each file declares which paths it
applies to, and the agent reads it only when it works with those files. This way the context is used more sparingly,
and the agent gets exactly the rules the current task needs.

## How I see the deployment on AWS

![Deployment on AWS](images/aws-deployment.png)

CI already checks the code style, runs the tests and builds the Docker image; CD will push the image to Amazon ECR and
update the service in ECS.

- **Amazon ECS.** The application is stateless and already packaged in a container, so ECS is a natural fit. If the
  team has little infrastructure experience, the Fargate launch type is better than EC2: AWS then takes care of the
  servers.
- **Auto scaling.** At least two tasks in two availability zones, scaling on CPU or request count. The maximum is
  limited by the number of database connections.
- **API Gateway and load balancer.** Requests from operators and devices first reach API Gateway: it terminates HTTPS
  and can limit the request rate per client. From there, a VPC Link passes the request to the ALB, which spreads it
  across the ECS tasks. Every API Gateway request is billed, but in return we get control at the entry point.
- **Database.** Start with RDS PostgreSQL Multi-AZ, move to Aurora with a separate reader endpoint as the load grows,
  and add RDS Proxy if connections run short.
- **Secrets and email.** Secrets are kept in Secrets Manager; emails go out through Amazon SES.
- **A large IoT system.** With a very large number of devices, AWS IoT Core with MQTT is worth a look.

## If microservices become necessary

If growth in load or in the domain does call for microservices, I would split the system like this:

- **Identity**: operators, login and tokens (or a ready service such as Cognito or Keycloak).
- **Devices**: devices, their keys and status.
- **Ingestion**: receiving and storing metrics, the most loaded part.
- **Alerting**: rules, their evaluation, opening and closing alerts.
- **Notifications**: sending email, SMS and push.

The services talk asynchronously through a broker (Kafka or Kinesis). Ingestion publishes an event for each new metric,
Alerting processes each device's metrics in order, and Notifications receives alert events through the existing
outbox.
