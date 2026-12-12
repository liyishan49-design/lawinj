' LawDesk - silent start at logon (no console window)
' If the Windows services (LVHENG_APP) are installed, do nothing.
Option Explicit
On Error Resume Next
Dim wmi, col, sh
Set wmi = GetObject("winmgmts:\\.\root\cimv2")
Set col = wmi.ExecQuery("SELECT Name FROM Win32_Service WHERE Name='LVHENG_APP'")
If Err.Number = 0 Then
  If col.Count > 0 Then WScript.Quit 0
End If
Err.Clear
Set sh = CreateObject("WScript.Shell")
sh.Run "powershell.exe -NoProfile -NonInteractive -ExecutionPolicy Bypass -WindowStyle Hidden -File ""D:\律衡\tools\start-all.ps1"" -NoBrowser", 0, False
Set sh = Nothing
