// SPDX-License-Identifier: GPL-3.0-only
// AdZero – Copyright (C) 2026 Jonathan Jackson – torusapps.com
// Forks must keep the torusapps.com credit. See NOTICE.
package uk.jj.adzero

import java.text.NumberFormat
import java.text.SimpleDateFormat
import java.time.DayOfWeek
import java.time.format.TextStyle
import java.util.Date
import java.util.Locale

/**
 * Statuses, reasons, categories and choices are kept, compared and saved as the English codes below, in every language.
 * These functions turn them into the language on screen, and only when they are shown.
 */
internal object Words {
    private val fixed=mapOf(
        "Protection off" to R.string.widget_off,
        "Starting protection" to R.string.w_starting_protection,
        "Protection active" to R.string.protection_active,
        "Reconnecting protection" to R.string.reconnecting_protection,
        "Reconnection failed" to R.string.reconnection_failed,
        "Protection unavailable" to R.string.w_protection_unavailable,
        "Checking resolver" to R.string.w_checking_resolver,
        "Resolver reachable" to R.string.w_resolver_reachable,
        "DNS resolver unavailable" to R.string.w_dns_resolver_unavailable,
        "DNS resolution failed" to R.string.w_dns_resolution_failed,
        "Private DNS · local rules inactive" to R.string.w_private_dns_local_rules_inactive,
        "Protection paused" to R.string.protection_paused,
        "DNS degraded" to R.string.w_dns_degraded,
        "Protection incomplete" to R.string.protection_incomplete,
        "Checking protection" to R.string.checking_protection,
        "Local protection active" to R.string.w_local_protection_active,
        "no live result yet" to R.string.w_no_live_result_yet,
        "recent cached answer" to R.string.w_recent_cached_answer,
        "Android did not establish the VPN" to R.string.w_android_did_not_establish_the_vpn,
        "Unable to establish filter" to R.string.w_unable_to_establish_filter,
        "Local VPN disconnected" to R.string.w_local_vpn_disconnected,
        "Another VPN or Android disconnected AdZero" to R.string.w_another_vpn_or_android_disconnected_adzero,
        "Encrypted DNS failed" to R.string.w_encrypted_dns_failed,
        "Local filtering paused" to R.string.w_local_filtering_paused,
        "No matching local rule; cached answer" to R.string.w_no_matching_local_rule_cached_answer,
        "No matching local rule; forwarded" to R.string.w_no_matching_local_rule_forwarded,
        "DNS queue busy" to R.string.w_dns_queue_busy,
        "Custom rule" to R.string.w_custom_rule,
        "Built-in advertising list" to R.string.w_built_in_advertising_list,
        "Built-in tracker list" to R.string.w_built_in_tracker_list,
        "Built-in advertising rules" to R.string.w_built_in_advertising_rules,
        "Advertising" to R.string.w_advertising,
        "Trackers" to R.string.w_trackers,
        "Malware / phishing" to R.string.w_malware_phishing,
        "Adult content" to R.string.w_adult_content,
        "Gambling / social" to R.string.w_gambling_social,
        "Custom rules" to R.string.w_custom_rules,
        "Combined / other" to R.string.w_combined_other,
        "Local VPN" to R.string.w_local_vpn,
        "Private DNS" to R.string.w_private_dns,
        "Basic" to R.string.w_basic,
        "Balanced" to R.string.w_balanced,
        "Maximum" to R.string.w_maximum,
        "Custom" to R.string.w_custom,
        "Not loaded" to R.string.w_not_loaded,
        "Mobile" to R.string.w_mobile,
        "Wi-Fi/default" to R.string.w_wi_fi_default,
        "No list sources loaded" to R.string.w_no_list_sources_loaded,
        "Blocked" to R.string.blocked,
        "Forwarded" to R.string.forwarded,
        "Error" to R.string.w_error,
        "Lightweight ads and trackers" to R.string.w_lightweight_ads_and_trackers,
        "Recommended everyday coverage" to R.string.w_recommended_everyday_coverage,
        "More aggressive blocking" to R.string.w_more_aggressive_blocking,
        "Increased privacy coverage" to R.string.w_increased_privacy_coverage,
        "Aggressive; more likely to break sites" to R.string.w_aggressive_more_likely_to_break_sites,
        "Known malicious and phishing domains" to R.string.w_known_malicious_and_phishing_domains,
        "Adult content and ads" to R.string.w_adult_content_and_ads,
        "Gambling sites and ads" to R.string.w_gambling_sites_and_ads,
        "Social media; restrictive" to R.string.w_social_media_restrictive,
        "Hosts-format advertisement and tracking list" to R.string.w_hosts_format_advertisement_and_tracking_list,
        "Selected profile waiting to load" to R.string.w_selected_profile_waiting_to_load,
        "previous rules retained" to R.string.w_previous_rules_retained,
        "Rules not reloaded" to R.string.w_rules_not_reloaded,
        "Incomplete protection · threat list pending" to R.string.w_incomplete_protection_threat_list_pending,
        "All selected lists available" to R.string.w_all_selected_lists_available,
        "Incomplete coverage" to R.string.w_incomplete_coverage,
        "List inventory unavailable · review filters" to R.string.w_list_inventory_unavailable_review_filters,
        "Downloaded" to R.string.w_downloaded,
        "Not downloaded" to R.string.w_not_downloaded,
        "Unknown error" to R.string.w_unknown_error,
        "Updating lists…" to R.string.w_updating_lists,
        "Waiting for Wi-Fi" to R.string.w_waiting_for_wi_fi,
        "Lists current" to R.string.w_lists_current,
        "Update cancelled" to R.string.w_update_cancelled,
        "Update failed" to R.string.w_update_failed,
        "Downloading custom list" to R.string.w_downloading_custom_list,
        "Refreshing subscription" to R.string.w_refreshing_subscription,
        "Another list update is already running" to R.string.w_another_list_update_is_already_running,
        "List update failed" to R.string.w_list_update_failed,
        "Custom list updated" to R.string.w_custom_list_updated,
        "Custom subscription added" to R.string.w_custom_subscription_added,
        "Subscription saved but disabled" to R.string.w_subscription_saved_but_disabled,
        "rule reload failed" to R.string.w_rule_reload_failed,
        "No remote source for this list" to R.string.w_no_remote_source_for_this_list,
        "Download cancelled" to R.string.w_download_cancelled,
        "Download failed" to R.string.w_download_failed,
        "Filter list exceeds 30 MB" to R.string.w_filter_list_exceeds_30_mb,
        "Filter list contains an oversized line" to R.string.w_filter_list_contains_an_oversized_line,
        "No supported domains in this list" to R.string.w_no_supported_domains_in_this_list,
        "Only HTTPS list addresses are supported" to R.string.w_only_https_list_addresses_are_supported,
        "No active network" to R.string.w_no_active_network,
        "Missing redirect" to R.string.w_missing_redirect,
        "Unsafe redirect" to R.string.w_unsafe_redirect,
        "Active network changed" to R.string.w_active_network_changed,
        "Too many redirects" to R.string.w_too_many_redirects,
        "List contains too few entries" to R.string.w_list_contains_too_few_entries,
        "Unable to store list" to R.string.w_unable_to_store_list,
        "Too many custom lists" to R.string.w_too_many_custom_lists,
        "Unable to save list inventory" to R.string.w_unable_to_save_list_inventory,
        "Unable to store custom list" to R.string.w_unable_to_store_custom_list,
        "Unable to replace custom list" to R.string.w_unable_to_replace_custom_list,
        "Review recovered list before enabling" to R.string.w_review_recovered_list_before_enabling,
        "Recovered damaged custom-list inventory. Review recovered entries." to R.string.w_recovered_damaged_custom_list_inventory_revi,
        "Recovered custom lists; review entries." to R.string.w_recovered_custom_lists_review_entries,
        "Recovered inventory cannot yet be saved; review storage space." to R.string.w_recovered_inventory_cannot_yet_be_saved,
        "Recovered interrupted custom-list refresh" to R.string.w_recovered_interrupted_custom_list_refresh,
        "Imported list" to R.string.w_imported_list,
        "Imported list (previous version)" to R.string.w_imported_list_previous_version,
        "Custom list" to R.string.w_custom_list,
        "Too many manual rules" to R.string.w_too_many_manual_rules,
        "Settings exceed backup limit" to R.string.w_settings_exceed_backup_limit,
        "A custom list is missing or exceeds 30 MB; backup not written" to R.string.w_a_custom_list_is_missing_or,
        "Backup exceeds the 256 MB supported size; backup not written" to R.string.w_backup_exceeds_the_256_mb_supported,
        "Backup entry exceeds supported size" to R.string.w_backup_entry_exceeds_supported_size,
        "Invalid domain in restored list" to R.string.w_invalid_domain_in_restored_list,
        "Too many domains in restored list" to R.string.w_too_many_domains_in_restored_list,
        "Unknown backup entry" to R.string.w_unknown_backup_entry,
        "Backup exceeds 256 MB" to R.string.w_backup_exceeds_256_mb,
        "Settings missing" to R.string.w_settings_missing,
        "List index missing" to R.string.w_list_index_missing,
        "Backup list inventory is incomplete" to R.string.w_backup_list_inventory_is_incomplete,
        "Invalid legacy backup" to R.string.w_invalid_legacy_backup,
        "Not a supported AdZero backup" to R.string.w_not_a_supported_adzero_backup,
        "Not an AdZero 1.0.2 backup" to R.string.w_not_an_adzero_1_0_2,
        "Invalid backup chunk" to R.string.w_invalid_backup_chunk,
        "Unexpected data after backup end" to R.string.w_unexpected_data_after_backup_end,
        "Unresolved restore recovery; reopen AdZero" to R.string.w_unresolved_restore_recovery_reopen_adzero,
        "Unable to save restore recovery record" to R.string.w_unable_to_save_restore_recovery_record,
        "Unable to stage existing lists" to R.string.w_unable_to_stage_existing_lists,
        "Unable to install restored lists" to R.string.w_unable_to_install_restored_lists,
        "Unable to commit restored settings" to R.string.w_unable_to_commit_restored_settings,
        "Unable to finish restore transaction" to R.string.w_unable_to_finish_restore_transaction,
        "Unable to retain interrupted restore" to R.string.w_unable_to_retain_interrupted_restore,
        "Unable to recover previous lists" to R.string.w_unable_to_recover_previous_lists,
        "Unable to recover settings" to R.string.w_unable_to_recover_settings,
        "Unable to finish recovery" to R.string.w_unable_to_finish_recovery,
        "Protection did not stop; restore not applied" to R.string.w_protection_did_not_stop_restore_not,
        "Dark" to R.string.w_dark,
        "Light" to R.string.w_light,
        "AMOLED black" to R.string.w_amoled_black,
        "Follow phone" to R.string.w_follow_phone,
        "Disabled" to R.string.w_disabled,
        "Until manually resumed" to R.string.w_until_manually_resumed,
        "Automatic" to R.string.w_automatic,
        "not detected" to R.string.w_not_detected,
        "Private DNS not detected" to R.string.w_private_dns_not_detected,
        "Private DNS configured" to R.string.w_private_dns_configured,
        "Automatic DNS detected" to R.string.w_automatic_dns_detected,
        "Different DNS provider detected" to R.string.w_different_dns_provider_detected,
        "No address returned (may be blocked; lookup failure is also possible)" to R.string.w_no_address_returned_may_be_blocked,
        "Sinkhole/loopback address returned (consistent with DNS blocking)" to R.string.w_sinkhole_loopback_address_returned_consisten,
        "A non-loopback address was returned; this sample does not confirm blocking" to R.string.w_a_non_loopback_address_was_returned,
        "Your downloaded blocklists, personal rules, app exclusions and live AdZero statistics do not work in Private DNS mode. Only the Android DNS provider decides what to block." to R.string.w_your_downloaded_blocklists_personal_rules_ap,
        "Local VPN uses your downloaded filters and provides live activity. Starting it may disconnect an existing VPN. If you need that VPN, stay in Private DNS mode." to R.string.w_local_vpn_uses_your_downloaded_filters
    )
    /** kinds: one letter for each blank, n for a number and t for a text. */
    private class Shape(text:String,val id:Int,val kinds:String){val pattern=Regex(text)}
    private val shapes=listOf(
        Shape("""live check (\d+)s ago""",R.string.w_live_check_s_ago,"n"),
        Shape("""(\d+) list domains""",R.string.w_list_domains,"n"),
        Shape("""(\d+) lists pending""",R.string.w_lists_pending,"n"),
        Shape("""(\d+) outdated""",R.string.w_outdated,"n"),
        Shape("""Checking (\d+) of (\d+) · (.+)""",R.string.w_checking_of,"nnt"),
        Shape("""(\d+) lists updated · (\d+) failed""",R.string.w_lists_updated_failed,"nn"),
        Shape("""(\d+) imported""",R.string.w_imported,"n"),
        Shape("""(\d+) duplicates""",R.string.w_duplicates,"n"),
        Shape("""(\d+) unsupported""",R.string.w_unsupported,"n"),
        Shape("""(\d+) rejected""",R.string.w_rejected,"n"),
        Shape("""(\d+) comments/blank""",R.string.w_comments_blank,"n"),
        Shape("""Saved but disabled: (.+)""",R.string.w_saved_but_disabled,"t"),
        Shape("""CNAME alias (\S+)""",R.string.w_cname_alias,"t"),
        Shape("""Android reports (\S+)\. AdZero cannot verify that every app uses it or that adverts are blocked\.""",R.string.w_android_reports_adzero_cannot_verify_that,"t"),
        Shape("""Expected: (\S+)\. Android reports: (.+)\. Review Android Private DNS settings\.""",R.string.w_expected_android_reports_review_android_priv,"tt"),
        Shape("""Filter list exceeds (\d+) unique domains""",R.string.w_filter_list_exceeds_unique_domains,"n"),
        Shape("""Active rule memory limit reached \((\d+)\); disable some lists""",R.string.w_active_rule_memory_limit_reached_disable,"n"),
        Shape("""Maximum of (\d+) custom lists reached""",R.string.w_maximum_of_custom_lists_reached,"n"),
        Shape("""Unsupported setting: (\S+)""",R.string.w_unsupported_setting,"t"),
        Shape("""Recovered list (\S+)""",R.string.w_recovered_list,"t")
    )
    private val hours=Regex("""(\d+) hours?""");private val days=Regex("""(\d+) days?""");private val minutes=Regex("""(\d+) minutes?""")
    private fun english()=Str.t(R.string.language_code)=="en"
    private fun locale():Locale=if(english())Locale.UK else Str.context().resources.configuration.locales[0]
    /** A code or an engine message in the language on screen. Anything not listed (names, addresses, system errors) stays as it is. */
    fun show(code:String?):String{val s=code.orEmpty();if(s.isEmpty()||english())return s;return part(s)?:if(" · " in s)s.split(" · ").joinToString(" · "){part(it)?:it}else s}
    /** Rule sources, kept as one line separated by commas. */
    fun sources(line:String):String=if(english())line else line.split(", ").joinToString(", "){show(it)}
    private fun part(s:String):String?{
        fixed[s]?.let{return Str.t(it)}
        hours.matchEntire(s)?.let{return hours(it.groupValues[1].toInt())};days.matchEntire(s)?.let{return days(it.groupValues[1].toInt())};minutes.matchEntire(s)?.let{val n=it.groupValues[1].toInt();return Str.q(R.plurals.minutes,n,number(n.toLong()))}
        for(shape in shapes){val found=shape.pattern.matchEntire(s)?:continue;return Str.f(shape.id,*found.groupValues.drop(1).mapIndexed{i,v->if(shape.kinds[i]=='n'&&v.length<16)number(v.toLong())else show(v)}.toTypedArray())}
        return null
    }
    fun hours(n:Int):String=if(english())"$n hours"else Str.q(R.plurals.hours,n,number(n.toLong()))
    fun days(n:Int):String=if(english())"$n days"else Str.q(R.plurals.days,n,number(n.toLong()))
    fun number(n:Long):String=NumberFormat.getIntegerInstance(locale()).format(n)
    /** A count on a widget: plain digits in English. */
    fun count(n:Long):String=if(english())n.toString()else number(n)
    fun date(ms:Long):String{val l=locale();return SimpleDateFormat(if(english())"dd MMM yyyy, HH:mm"else android.text.format.DateFormat.getBestDateTimePattern(l,"ddMMMyyyyHHmm"),l).format(Date(ms))}
    /** Two letters in English, the usual short name elsewhere. */
    fun day(d:DayOfWeek):String=if(english())d.name.take(2)else d.getDisplayName(TextStyle.SHORT_STANDALONE,locale())
}
