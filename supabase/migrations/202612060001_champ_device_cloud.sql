create table champ_private.client_devices (
 user_id uuid primary key references auth.users(id) on delete cascade,
 token_digest bytea not null unique,
 device_digest text check (device_digest ~ '^[0-9a-f]{64}$')
);
create table champ_private.cloud_profiles (
 user_id uuid primary key references auth.users(id) on delete cascade,
 snapshot jsonb not null check (jsonb_typeof(snapshot) = 'object' and snapshot ? 'settings' and jsonb_typeof(snapshot->'settings')='array' and octet_length(snapshot::text)<=524288)
);
alter table champ_private.client_devices enable row level security;
alter table champ_private.cloud_profiles enable row level security;
revoke all on champ_private.client_devices, champ_private.cloud_profiles from public, anon, authenticated;

create function public.champ_pair_client() returns text language plpgsql security definer set search_path='' as $$
declare uid uuid := auth.uid(); token text;
begin
 if uid is null or not exists(select 1 from public.champ_entitlements where user_id=uid) then raise insufficient_privilege using message='Active license required'; end if;
 token := replace(gen_random_uuid()::text,'-','') || replace(gen_random_uuid()::text,'-','');
 insert into champ_private.client_devices(user_id,token_digest) values(uid,sha256(convert_to(token,'UTF8')))
 on conflict(user_id) do update set token_digest=excluded.token_digest, device_digest=null;
 return token;
end $$;
revoke all on function public.champ_pair_client() from public, anon;
grant execute on function public.champ_pair_client() to authenticated;

create function public.champ_client_request(p_token text,p_device text,p_action text,p_snapshot jsonb default null)
returns jsonb language plpgsql security definer set search_path='' as $$
declare uid uuid; snapshot_value jsonb;
begin
 if p_token is null or p_token !~ '^[0-9a-f]{64}$' or p_device is null or p_device !~ '^[0-9a-f]{64}$' then raise insufficient_privilege using message='Invalid device credentials'; end if;
 select d.user_id into uid from champ_private.client_devices d join public.champ_entitlements e on e.user_id=d.user_id
 where d.token_digest=sha256(convert_to(p_token,'UTF8')) and (d.device_digest is null or d.device_digest=p_device) for update of d;
 if uid is null then raise insufficient_privilege using message='License or device rejected'; end if;
 update champ_private.client_devices set device_digest=p_device where user_id=uid and device_digest is null;
 case p_action
 when 'check' then return 'true'::jsonb;
 when 'save' then
 if p_snapshot is null or jsonb_typeof(p_snapshot->'settings') is distinct from 'array' then raise data_exception using message='Invalid configuration'; end if;
 insert into champ_private.cloud_profiles(user_id,snapshot) values(uid,jsonb_build_object('settings',p_snapshot->'settings'))
 on conflict(user_id) do update set snapshot=excluded.snapshot;
 return 'true'::jsonb;
 when 'load' then select snapshot into snapshot_value from champ_private.cloud_profiles where user_id=uid; return snapshot_value;
 else raise data_exception using message='Unknown action';
 end case;
end $$;
revoke all on function public.champ_client_request(text,text,text,jsonb) from public;
grant execute on function public.champ_client_request(text,text,text,jsonb) to anon,authenticated;