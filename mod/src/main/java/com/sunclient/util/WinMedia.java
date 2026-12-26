package com.sunclient.util;

import com.sunclient.SunClient;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.nio.charset.Charset;

/**
 * Now playing on Windows: the system media session (what the volume flyout shows), so Spotify, Apple Music,
 * browsers and other players all work with no permission prompt. One hidden PowerShell process reads it once a
 * second and prints a line; controls run a short PowerShell each. Used by {@link NowPlaying}.
 */
final class WinMedia {
    private WinMedia() {}

    private static final String PRELUDE =
            "$ErrorActionPreference='SilentlyContinue'\n" +
            "[Console]::OutputEncoding=[Text.Encoding]::UTF8\n" +
            "Add-Type -AssemblyName System.Runtime.WindowsRuntime\n" +
            "$asTask=([System.WindowsRuntimeSystemExtensions].GetMethods()|?{$_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1'})[0]\n" +
            "function Await($op,[Type]$t){$k=$asTask.MakeGenericMethod($t).Invoke($null,@($op));$k.Wait(-1)|Out-Null;$k.Result}\n" +
            "$M=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager,Windows.Media.Control,ContentType=WindowsRuntime]\n" +
            "$mgr=Await ($M::RequestAsync()) ($M)\n" +
            "function Clean($x){if($x -eq $null){''}else{([string]$x) -replace \"[`t`r`n]\",' '}}\n";

    private static String pollScript(File artDir) {
        String dir = artDir.getAbsolutePath().replace("'", "''");
        return PRELUDE +
            "$P=[Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties,Windows.Media.Control,ContentType=WindowsRuntime]\n" +
            "$R=[Windows.Storage.Streams.IRandomAccessStreamWithContentType,Windows.Storage.Streams,ContentType=WindowsRuntime]\n" +
            "$dir='" + dir + "'; New-Item -ItemType Directory -Force -Path $dir|Out-Null\n" +
            "$last=''; $art=''; $n=0\n" +
            "while(Get-Process -Id " + com.sunclient.net.NoLeftovers.pid() + "){\n" +
            " $out='N'\n" +
            " $s=$mgr.GetCurrentSession()\n" +
            " if($s){\n" +
            "  $p=Await ($s.TryGetMediaPropertiesAsync()) ($P)\n" +
            "  $i=$s.GetPlaybackInfo(); $tl=$s.GetTimelineProperties()\n" +
            "  $st=switch($i.PlaybackStatus.ToString()){'Playing'{'playing'}'Paused'{'paused'}default{'stopped'}}\n" +
            "  $pos=$tl.Position.TotalSeconds\n" +
            "  if($st -eq 'playing' -and $tl.LastUpdatedTime.Year -gt 2000){$pos+=([DateTimeOffset]::Now-$tl.LastUpdatedTime).TotalSeconds}\n" +
            "  $dur=($tl.EndTime-$tl.StartTime).TotalSeconds\n" +
            "  $key=(Clean $s.SourceAppUserModelId)+'|'+(Clean $p.Title)+'|'+(Clean $p.Artist)\n" +
            "  if($key -ne $last){\n" +
            "   $last=$key; $art=''\n" +
            "   if($p.Thumbnail){\n" +
            "    $n++; $f=Join-Path $dir ('art-'+($n%2)+'.img')\n" +
            "    $ras=Await ($p.Thumbnail.OpenReadAsync()) ($R)\n" +
            "    if($ras){$in=[System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($ras);$fs=[IO.File]::Create($f);$in.CopyTo($fs);$fs.Close();$in.Close();$art=$f}\n" +
            "   }\n" +
            "  }\n" +
            "  $inv=[Globalization.CultureInfo]::InvariantCulture\n" +
            "  $out='T'+\"`t\"+(Clean $s.SourceAppUserModelId)+\"`t\"+$st+\"`t\"+(Clean $p.Title)+\"`t\"+(Clean $p.Artist)+\"`t\"+(Clean $p.AlbumTitle)+\"`t\"+$dur.ToString($inv)+\"`t\"+$pos.ToString($inv)+\"`t\"+$art+\"`t\"+$key\n" +
            " }\n" +
            " [Console]::Out.WriteLine($out); [Console]::Out.Flush()\n" +
            " Start-Sleep -Milliseconds 1000\n" +
            "}\n";
    }

    private static Process proc;

    /** Runs the poller; calls {@code sink} with each parsed track (null = nothing playing). Blocks until stopped. */
    static void run(File artDir, Sink sink) {
        try {
            Process p = com.sunclient.net.NoLeftovers.helper(powershell(pollScript(artDir)));
            synchronized (WinMedia.class) { proc = p; }
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), Charset.forName("UTF-8")));
            String line, artFor = "";
            BufferedImage art = null;
            while ((line = r.readLine()) != null) {
                line = line.replace("﻿", "");
                if (!line.startsWith("T\t")) { if (line.equals("N")) sink.track(null, null, false); continue; }
                String[] f = line.split("\t", -1);
                if (f.length < 10) continue;
                NowPlaying.Track t = new NowPlaying.Track();
                t.app = appName(f[1]); t.state = f[2]; t.title = f[3]; t.artist = f[4]; t.album = f[5];
                t.duration = num(f[6]); t.position = num(f[7]); t.id = f[9];
                boolean newArt = false;
                if (!f[8].equals(artFor) || !t.id.equals(lastId)) {
                    artFor = f[8];
                    art = null;
                    if (!artFor.isEmpty()) try { art = ImageIO.read(new File(artFor)); } catch (Exception ignored) {}
                    newArt = true;
                }
                lastId = t.id;
                sink.track(t, art, newArt);
            }
        } catch (Exception e) {
            SunClient.LOG.debug("Windows media session unavailable", e);
        }
    }

    private static String lastId = "";

    interface Sink { void track(NowPlaying.Track t, BufferedImage art, boolean newArt); }

    static synchronized void stop() {
        if (proc != null) proc.destroy();
        proc = null;
    }

    /** play/pause, next, previous, or seek to {@code seconds}. */
    static void control(String what, double seconds) {
        String call;
        if ("playpause".equals(what)) call = "TryTogglePlayPauseAsync()";
        else if ("next".equals(what)) call = "TrySkipNextAsync()";
        else if ("previous".equals(what)) call = "TrySkipPreviousAsync()";
        else call = "TryChangePlaybackPositionAsync([long](" + String.format(java.util.Locale.ROOT, "%.3f", seconds) + "*10000000))";
        try {
            Process p = com.sunclient.net.NoLeftovers.helper(powershell(PRELUDE + "$s=$mgr.GetCurrentSession(); if($s){Await ($s." + call + ") ([bool])|Out-Null}\n"));
            p.getInputStream().close();
            p.waitFor();
        } catch (Exception e) {
            SunClient.LOG.debug("media control failed", e);
        }
    }

    private static Process powershell(String script) throws Exception {
        String enc = javax.xml.bind.DatatypeConverter.printBase64Binary(script.getBytes("UTF-16LE"));
        return new ProcessBuilder("powershell", "-NoProfile", "-NonInteractive", "-WindowStyle", "Hidden",
                "-ExecutionPolicy", "Bypass", "-EncodedCommand", enc).redirectErrorStream(true).start();
    }

    /** "Spotify.exe", "SpotifyAB.SpotifyMusic_…!Spotify", "AppleInc.AppleMusicWin_…!App", "Chrome" → a short name. */
    static String appName(String aumid) {
        String l = aumid.toLowerCase();
        if (l.contains("spotify")) return "Spotify";
        if (l.contains("applemusic") || l.contains("itunes")) return "Music";
        if (l.contains("chrome")) return "Chrome";
        if (l.contains("msedge") || l.contains("microsoftedge")) return "Edge";
        if (l.contains("firefox")) return "Firefox";
        if (l.contains("zunemusic") || l.contains("media")) return "Media Player";
        String s = aumid;
        int bang = s.lastIndexOf('!');
        if (bang >= 0 && bang < s.length() - 1 && !s.substring(bang + 1).equalsIgnoreCase("app")) s = s.substring(bang + 1);
        else if (bang >= 0) s = s.substring(0, bang);
        int us = s.indexOf('_');
        if (us > 0) s = s.substring(0, us);
        int dot = s.lastIndexOf('.');
        if (s.toLowerCase().endsWith(".exe")) s = s.substring(0, s.length() - 4);
        else if (dot >= 0 && dot < s.length() - 1) s = s.substring(dot + 1);
        return s.isEmpty() ? "Media" : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static double num(String s) {
        try { return Double.parseDouble(s.trim()); } catch (Exception e) { return 0; }
    }
}
