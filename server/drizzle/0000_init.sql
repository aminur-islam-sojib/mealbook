CREATE SEQUENCE "public"."version_seq" INCREMENT BY 1 MINVALUE 1 MAXVALUE 9223372036854775807 START WITH 1 CACHE 1;--> statement-breakpoint
CREATE TABLE "activity" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"actor_member_id" uuid,
	"action" text NOT NULL,
	"entity" text NOT NULL,
	"entity_id" text,
	"before" jsonb,
	"after" jsonb,
	"at" timestamp with time zone DEFAULT now() NOT NULL,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL
);
--> statement-breakpoint
CREATE TABLE "applied_ops" (
	"op_id" uuid PRIMARY KEY NOT NULL,
	"user_id" uuid NOT NULL,
	"mess_id" uuid NOT NULL,
	"result" jsonb NOT NULL,
	"at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
CREATE TABLE "costs" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"day" integer NOT NULL,
	"kind" text NOT NULL,
	"amount" bigint NOT NULL,
	"title" text NOT NULL,
	"note" text DEFAULT '' NOT NULL,
	"paid_by_member_id" uuid,
	"charged_member_id" uuid,
	"status" text NOT NULL,
	"created_by" uuid NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "deposits" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"day" integer NOT NULL,
	"member_id" uuid NOT NULL,
	"amount" bigint NOT NULL,
	"method" text NOT NULL,
	"note" text DEFAULT '' NOT NULL,
	"status" text NOT NULL,
	"created_by" uuid NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "duties" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"day" integer NOT NULL,
	"member_id" uuid NOT NULL,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "invites" (
	"code" text PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"claim_member_id" uuid,
	"created_by" uuid NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"expires_at" timestamp with time zone NOT NULL,
	"uses_left" integer NOT NULL
);
--> statement-breakpoint
CREATE TABLE "meal_defaults" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"member_id" uuid NOT NULL,
	"meal_type_id" uuid NOT NULL,
	"qty" integer NOT NULL,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "meal_locks" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"day" integer NOT NULL,
	"meal_type_id" uuid NOT NULL,
	"locked_at" timestamp with time zone DEFAULT now() NOT NULL,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "meal_types" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"name" text NOT NULL,
	"weight" integer NOT NULL,
	"cutoff_day_offset" integer NOT NULL,
	"cutoff_minute" integer NOT NULL,
	"sort" integer NOT NULL,
	"active" boolean DEFAULT true NOT NULL,
	"lock_from_day" integer NOT NULL,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "meals" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"member_id" uuid NOT NULL,
	"day" integer NOT NULL,
	"meal_type_id" uuid NOT NULL,
	"qty" integer NOT NULL,
	"guest_qty" integer DEFAULT 0 NOT NULL,
	"weight" integer NOT NULL,
	"locked" boolean DEFAULT false NOT NULL,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "members" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"user_id" uuid,
	"name" text NOT NULL,
	"role" text NOT NULL,
	"joined_day" integer NOT NULL,
	"left_day" integer,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "messes" (
	"id" uuid PRIMARY KEY NOT NULL,
	"name" text NOT NULL,
	"shared_split" text DEFAULT 'EQUAL' NOT NULL,
	"month_start_day" integer DEFAULT 1 NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"created_by_user" uuid NOT NULL,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "period_results" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"period_id" uuid NOT NULL,
	"member_id" uuid NOT NULL,
	"meal_units" bigint NOT NULL,
	"meal_cost" bigint NOT NULL,
	"shared_cost" bigint NOT NULL,
	"personal_cost" bigint NOT NULL,
	"credits" bigint NOT NULL,
	"carry_in" bigint NOT NULL,
	"balance" bigint NOT NULL,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "periods" (
	"id" uuid PRIMARY KEY NOT NULL,
	"mess_id" uuid NOT NULL,
	"start_day" integer NOT NULL,
	"end_day" integer NOT NULL,
	"status" text NOT NULL,
	"manager_member_id" uuid,
	"closed_at" timestamp with time zone,
	"closed_by" uuid,
	"version" bigint DEFAULT nextval('version_seq') NOT NULL,
	"updated_at" timestamp with time zone DEFAULT now() NOT NULL,
	"updated_by" uuid,
	"deleted" boolean DEFAULT false NOT NULL
);
--> statement-breakpoint
CREATE TABLE "sessions" (
	"token_hash" text PRIMARY KEY NOT NULL,
	"user_id" uuid NOT NULL,
	"device" text,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"last_used_at" timestamp with time zone DEFAULT now() NOT NULL,
	"expires_at" timestamp with time zone NOT NULL
);
--> statement-breakpoint
CREATE TABLE "users" (
	"id" uuid PRIMARY KEY NOT NULL,
	"google_sub" text,
	"email" text,
	"name" text NOT NULL,
	"photo_url" text,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"deleted_at" timestamp with time zone,
	CONSTRAINT "users_googleSub_unique" UNIQUE("google_sub")
);
--> statement-breakpoint
ALTER TABLE "activity" ADD CONSTRAINT "activity_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "activity" ADD CONSTRAINT "activity_actor_member_id_members_id_fk" FOREIGN KEY ("actor_member_id") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "applied_ops" ADD CONSTRAINT "applied_ops_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "costs" ADD CONSTRAINT "costs_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "costs" ADD CONSTRAINT "costs_paid_by_member_id_members_id_fk" FOREIGN KEY ("paid_by_member_id") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "costs" ADD CONSTRAINT "costs_charged_member_id_members_id_fk" FOREIGN KEY ("charged_member_id") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "costs" ADD CONSTRAINT "costs_created_by_members_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "deposits" ADD CONSTRAINT "deposits_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "deposits" ADD CONSTRAINT "deposits_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "deposits" ADD CONSTRAINT "deposits_created_by_members_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "duties" ADD CONSTRAINT "duties_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "duties" ADD CONSTRAINT "duties_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "invites" ADD CONSTRAINT "invites_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "invites" ADD CONSTRAINT "invites_claim_member_id_members_id_fk" FOREIGN KEY ("claim_member_id") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "invites" ADD CONSTRAINT "invites_created_by_members_id_fk" FOREIGN KEY ("created_by") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "meal_defaults" ADD CONSTRAINT "meal_defaults_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "meal_defaults" ADD CONSTRAINT "meal_defaults_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "meal_defaults" ADD CONSTRAINT "meal_defaults_meal_type_id_meal_types_id_fk" FOREIGN KEY ("meal_type_id") REFERENCES "public"."meal_types"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "meal_locks" ADD CONSTRAINT "meal_locks_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "meal_locks" ADD CONSTRAINT "meal_locks_meal_type_id_meal_types_id_fk" FOREIGN KEY ("meal_type_id") REFERENCES "public"."meal_types"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "meal_types" ADD CONSTRAINT "meal_types_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "meals" ADD CONSTRAINT "meals_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "meals" ADD CONSTRAINT "meals_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "meals" ADD CONSTRAINT "meals_meal_type_id_meal_types_id_fk" FOREIGN KEY ("meal_type_id") REFERENCES "public"."meal_types"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "members" ADD CONSTRAINT "members_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "members" ADD CONSTRAINT "members_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "messes" ADD CONSTRAINT "messes_created_by_user_users_id_fk" FOREIGN KEY ("created_by_user") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "period_results" ADD CONSTRAINT "period_results_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "period_results" ADD CONSTRAINT "period_results_period_id_periods_id_fk" FOREIGN KEY ("period_id") REFERENCES "public"."periods"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "period_results" ADD CONSTRAINT "period_results_member_id_members_id_fk" FOREIGN KEY ("member_id") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "periods" ADD CONSTRAINT "periods_mess_id_messes_id_fk" FOREIGN KEY ("mess_id") REFERENCES "public"."messes"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "periods" ADD CONSTRAINT "periods_manager_member_id_members_id_fk" FOREIGN KEY ("manager_member_id") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "periods" ADD CONSTRAINT "periods_closed_by_members_id_fk" FOREIGN KEY ("closed_by") REFERENCES "public"."members"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "sessions" ADD CONSTRAINT "sessions_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE no action ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "activity_mess_id_version_index" ON "activity" USING btree ("mess_id","version");--> statement-breakpoint
CREATE INDEX "applied_ops_at_index" ON "applied_ops" USING btree ("at");--> statement-breakpoint
CREATE INDEX "costs_mess_id_version_index" ON "costs" USING btree ("mess_id","version");--> statement-breakpoint
CREATE INDEX "costs_mess_id_day_index" ON "costs" USING btree ("mess_id","day");--> statement-breakpoint
CREATE INDEX "deposits_mess_id_version_index" ON "deposits" USING btree ("mess_id","version");--> statement-breakpoint
CREATE INDEX "deposits_mess_id_day_index" ON "deposits" USING btree ("mess_id","day");--> statement-breakpoint
CREATE INDEX "duties_mess_id_version_index" ON "duties" USING btree ("mess_id","version");--> statement-breakpoint
CREATE UNIQUE INDEX "duties_mess_id_day_member_id_index" ON "duties" USING btree ("mess_id","day","member_id");--> statement-breakpoint
CREATE INDEX "meal_defaults_mess_id_version_index" ON "meal_defaults" USING btree ("mess_id","version");--> statement-breakpoint
CREATE UNIQUE INDEX "meal_defaults_member_id_meal_type_id_index" ON "meal_defaults" USING btree ("member_id","meal_type_id");--> statement-breakpoint
CREATE INDEX "meal_locks_mess_id_version_index" ON "meal_locks" USING btree ("mess_id","version");--> statement-breakpoint
CREATE UNIQUE INDEX "meal_locks_mess_id_day_meal_type_id_index" ON "meal_locks" USING btree ("mess_id","day","meal_type_id");--> statement-breakpoint
CREATE INDEX "meal_locks_meal_type_id_day_index" ON "meal_locks" USING btree ("meal_type_id","day");--> statement-breakpoint
CREATE INDEX "meal_types_mess_id_version_index" ON "meal_types" USING btree ("mess_id","version");--> statement-breakpoint
CREATE INDEX "meals_mess_id_version_index" ON "meals" USING btree ("mess_id","version");--> statement-breakpoint
CREATE INDEX "meals_mess_id_day_index" ON "meals" USING btree ("mess_id","day");--> statement-breakpoint
CREATE UNIQUE INDEX "meals_member_id_day_meal_type_id_index" ON "meals" USING btree ("member_id","day","meal_type_id");--> statement-breakpoint
CREATE INDEX "members_mess_id_version_index" ON "members" USING btree ("mess_id","version");--> statement-breakpoint
CREATE UNIQUE INDEX "members_one_owner" ON "members" USING btree ("mess_id") WHERE role = 'OWNER';--> statement-breakpoint
CREATE UNIQUE INDEX "members_one_manager" ON "members" USING btree ("mess_id") WHERE role = 'MANAGER';--> statement-breakpoint
CREATE UNIQUE INDEX "members_one_current_row_per_user" ON "members" USING btree ("mess_id","user_id") WHERE user_id is not null and left_day is null;--> statement-breakpoint
CREATE INDEX "members_user_id_index" ON "members" USING btree ("user_id");--> statement-breakpoint
CREATE INDEX "messes_id_version_index" ON "messes" USING btree ("id","version");--> statement-breakpoint
CREATE INDEX "period_results_mess_id_version_index" ON "period_results" USING btree ("mess_id","version");--> statement-breakpoint
CREATE UNIQUE INDEX "period_results_period_id_member_id_index" ON "period_results" USING btree ("period_id","member_id");--> statement-breakpoint
CREATE INDEX "periods_mess_id_version_index" ON "periods" USING btree ("mess_id","version");--> statement-breakpoint
CREATE UNIQUE INDEX "periods_one_open" ON "periods" USING btree ("mess_id") WHERE status = 'OPEN';--> statement-breakpoint
CREATE INDEX "sessions_user_id_index" ON "sessions" USING btree ("user_id");