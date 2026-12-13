# Hide files

Amarok works on whole folders. For your first try, use a folder containing a copy of a photo you can afford to lose.

:::warning
Hiding is not encryption. Back up important files outside the folder before you start.
:::

## Choose a method

Open **Settings → File hiding method**.

| Method | What changes | Requires root? |
| --- | --- | --- |
| **Obfuscate** | Renames files and folders. The default **Obfuscate filenames** option leaves file contents intact. | No |
| **NoMedia** | Adds a `.nomedia` file to tell galleries to skip the folder. File managers can still see the files. | No |
| **Chmod** | Changes folder permissions to restrict access. | Yes |

With **Obfuscate**, you can also scramble file headers or text. These options change file contents. Don’t rename or edit obfuscated files while they’re hidden.

## Hide and reveal a folder

1. Open **Files**, tap **+**, choose the folder and tap **Use this folder**.
2. Tap **Hide** on the Files tab. This affects all folders on that tab, not your apps.
3. Check the result in your gallery or file manager, depending on the method.
4. Tap **Reveal** and check that the files open normally. To stop managing the folder, swipe its row and confirm removal.

Reveal everything before uninstalling Amarok or clearing its data. If files are missing, follow the [recovery guide](faq.md#how-can-i-recover-hidden-items) before reinstalling.
