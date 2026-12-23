/**
 * Saves a Blob as a file. Browsers have no "save" function for scripts: the usual way is a
 * temporary object URL (blob:...) on a hidden link with a download attribute, clicked once.
 */
export function saveFile(blob, fileName) {
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = fileName
  document.body.appendChild(link)
  link.click()
  link.remove()
  URL.revokeObjectURL(url) // free the memory the blob URL holds
}
