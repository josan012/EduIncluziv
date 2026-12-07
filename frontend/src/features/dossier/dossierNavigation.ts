let pendingStudentId: string | undefined

export function stageDossierStudent(studentId: string | undefined) {
  pendingStudentId = studentId
}

export function peekDossierStudent() {
  return pendingStudentId
}

export function clearDossierStudent() {
  pendingStudentId = undefined
}
